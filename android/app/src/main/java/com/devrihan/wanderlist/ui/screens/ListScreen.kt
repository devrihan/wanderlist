package com.devrihan.wanderlist.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.devrihan.wanderlist.data.CATEGORIES
import com.devrihan.wanderlist.data.CategoryId
import com.devrihan.wanderlist.data.Invite
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.LatLng
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.logic.DEFAULT_FILTERS
import com.devrihan.wanderlist.logic.Filters
import com.devrihan.wanderlist.logic.ListTab
import com.devrihan.wanderlist.logic.Sort
import com.devrihan.wanderlist.logic.activeCount
import com.devrihan.wanderlist.logic.applyFilters
import com.devrihan.wanderlist.logic.distanceTo
import com.devrihan.wanderlist.logic.listsOf
import com.devrihan.wanderlist.logic.weekendLabel
import com.devrihan.wanderlist.ui.Art
import com.devrihan.wanderlist.ui.Avatar
import com.devrihan.wanderlist.ui.AvatarStack
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Field
import com.devrihan.wanderlist.ui.HRow
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.InviteRow
import com.devrihan.wanderlist.ui.ItemCard
import com.devrihan.wanderlist.ui.LocStatus
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.card
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.gel
import com.devrihan.wanderlist.ui.glass
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.Spinner
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.paperRing
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.rememberLast
import com.devrihan.wanderlist.ui.tapArea
import com.devrihan.wanderlist.ui.theme.Serif
import com.devrihan.wanderlist.ui.theme.TIGHT
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.launch

private val S16 = RoundedCornerShape(16.dp)
private val S12 = RoundedCornerShape(12.dp)

/** Long-press without movement (moving > 12dp cancels); no visual hint. */
private fun Modifier.hold(onHold: () -> Unit, ms: Long): Modifier = pointerInput(ms) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val slop = 12.dp.toPx()
        val cancelled = withTimeoutOrNull(ms) {
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                if (!ch.pressed) return@withTimeoutOrNull true
                if ((ch.position - down.position).getDistance() > slop) return@withTimeoutOrNull true
            }
            @Suppress("UNREACHABLE_CODE")
            true
        }
        if (cancelled == null) onHold()
    }
}

/** `border-2 border-dashed border-line` */
private fun Modifier.dashed(color: Color, radius: Dp, width: Dp = 2.dp) = drawBehind {
    val w = width.toPx()
    drawRoundRect(
        color,
        topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx() - w / 2),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}

/** The small accent count bubble with a paper ring (`ring-2 ring-paper`). */
@Composable
private fun Badge(n: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .paperRing()
            .size(20.dp)
            .background(Wl.c.accent, CircleShape),
        contentAlignment = Alignment.Center,
    ) { T("$n", sans(11f, W.Bold, lineHeight = 1f), color = Color.White) }
}

@Composable
fun ListScreen(
    items: List<Item>,
    now: Long,
    onOpen: (Item) -> Unit,
    onToggle: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    tab: ListTab,
    onTab: (ListTab) -> Unit,
    filters: Filters,
    onFilters: (Filters) -> Unit,
    onOpenFilters: () -> Unit,
    me: Profile,
    profiles: Map<String, Profile>,
    buddies: List<Profile>,
    incoming: List<Invite>,
    onBuddies: () -> Unit,
    onRespond: (String, Boolean) -> Unit,
    guest: Boolean,
    onHold: () -> Unit,
    holdMs: Long,
    here: LatLng?,
    locStatus: LocStatus,
    onLocate: suspend () -> LatLng?,
    onEditList: (String) -> Unit,
    onPlan: (List<String>) -> Unit,
    state: LazyListState,
) {
    val c = Wl.c
    val scope = rememberCoroutineScope()
    val holdState = rememberUpdatedState(onHold)

    val todo = remember(items) { items.filter { !it.done } }
    val done = remember(items) { items.filter { it.done } }
    val base = if (tab == ListTab.todo) todo else done
    val visible = remember(items, filters, tab, me.id, here) { applyFilters(items, filters, tab, me.id, here) }
    val lists = remember(items) { listsOf(items) }
    val nearby = remember(todo, here) { if (here == null) 0 else todo.count { (distanceTo(it, here) ?: Double.POSITIVE_INFINITY) <= 3 } }
    val listTodo = remember(todo, filters.list) { filters.list?.let { l -> todo.filter { it.lists?.contains(l) == true } } ?: emptyList() }
    val nearest = filters.sort == Sort.nearest
    val toggleNear: () -> Unit = {
        scope.launch {
            if (nearest) {
                onFilters(filters.copy(sort = Sort.newest))
                return@launch
            }
            if (here == null && onLocate() == null) return@launch
            onFilters(filters.copy(sort = Sort.nearest))
        }
    }
    val active = activeCount(filters)
    val isFiltered = active > 0 || filters.query.trim().isNotEmpty()
    val counts = remember(base) { base.groupingBy { it.category }.eachCount() }
    val chips = CATEGORIES.filter { (counts[it.id] ?: 0) > 0 || it.id in filters.categories }
    val toggleCat: (CategoryId) -> Unit = { id ->
        onFilters(filters.copy(categories = if (id in filters.categories) filters.categories - id else filters.categories + id))
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp

    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = top, bottom = 144.dp),
    ) {
        // ── header ─────────────────────────────────────────────────────────────
        item(key = "header", contentType = "header") {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    HRow(
                        6.dp,
                        Modifier
                            .glass(CircleShape)
                            .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        Icon(Lucide.Sun, c.accent, size = 16.dp, strokeWidth = 2.5f)
                        T(weekendLabel(now), sans(12.5f, W.Semibold), color = c.ink2)
                    }
                    Spacer(Modifier.weight(1f))
                    HRow(8.dp) {
                        if (!guest) {
                            Box {
                                HRow(
                                    6.dp,
                                    Modifier
                                        .height(40.dp)
                                        .press(scale = 0.92f) {
                                            Haptics.tap()
                                            onBuddies()
                                        }
                                        .glass(CircleShape)
                                        .padding(4.dp),
                                ) {
                                    if (buddies.isNotEmpty()) {
                                        AvatarStack(buddies, size = 30.dp)
                                    } else {
                                        Box(Modifier.size(30.dp).background(c.paper2, CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(Lucide.UserPlus, c.ink2, size = 16.dp)
                                        }
                                    }
                                    Avatar(me, 32.dp, ring = true)
                                }
                                if (incoming.isNotEmpty()) Badge(incoming.size, Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp))
                            }
                        }
                        Box(
                            Modifier
                                .size(40.dp)
                                .press(scale = 0.9f) {
                                    Haptics.tap()
                                    onSettings()
                                }
                                .glass(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Lucide.Settings2, c.ink2, size = 19.dp) }
                    }
                }

                T(
                    if (guest) {
                        buildAnnotatedString { append("Hey there 👋") }
                    } else {
                        buildAnnotatedString {
                            append("Hey ")
                            withStyle(SpanStyle(color = c.ink)) { append("@${me.username}") }
                            append(" 👋")
                        }
                    },
                    sans(14f, W.Semibold),
                    Modifier.padding(top = 24.dp),
                    color = c.ink2,
                )

                T(
                    buildAnnotatedString {
                        append("Where to\n")
                        withStyle(
                            SpanStyle(
                                fontFamily = Serif,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Normal,
                                fontSize = 50.sp,
                                letterSpacing = (-0.01).em,
                                color = c.accent,
                            ),
                        ) { append("next?") }
                    },
                    sans(40f, W.Extrabold, lineHeight = 1.02f, tracking = -0.035f),
                    Modifier
                        .padding(top = 4.dp)
                        .hold({ holdState.value() }, holdMs),
                )
                T(
                    if (todo.isEmpty()) "Save places, cafés and things to do."
                    else "${todo.size} idea${if (todo.size == 1) "" else "s"} saved" + if (done.isNotEmpty()) " · ${done.size} explored" else "",
                    sans(14f),
                    Modifier.padding(top = 8.dp),
                    color = c.ink2,
                )
                if (nearby > 0 && tab == ListTab.todo && !nearest) {
                    HRow(
                        6.dp,
                        Modifier
                            .padding(top = 8.dp)
                            .press(scale = 0.96f, onClick = toggleNear),
                    ) {
                        Icon(Lucide.LocateFixed, c.accentInk, size = 14.dp, strokeWidth = 2.6f)
                        T(
                            "${if (nearby == 1) "1 spot" else "$nearby spots"} within 3 km of you →",
                            sans(13f, W.Bold),
                            color = c.accentInk,
                        )
                    }
                }

                // invites
                AnimatedVisibility(incoming.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        incoming.forEach { inv -> androidx.compose.runtime.key(inv.rowId) { InviteRow(inv, onRespond) } }
                    }
                }

                // to go / been there
                Segment(tab, todo.size, done.size) {
                    Haptics.tap()
                    onTab(it)
                }

                // search + filter
                if (base.isNotEmpty()) SearchRow(tab, filters, onFilters, active, onOpenFilters)
            }
        }

        // ── collections ───────────────────────────────────────────────────────
        if (lists.isNotEmpty()) {
            item(key = "lists", contentType = "lists") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    lists.forEach { l ->
                        val on = filters.list == l.name
                        val bg by animateColorAsState(if (on) c.accent else c.surface, tween(150), label = "bg")
                        val bd by animateColorAsState(if (on) c.accent else c.line, tween(150), label = "bd")
                        val fg = if (on) Color.White else c.ink2
                        HRow(
                            6.dp,
                            Modifier
                                .press(scale = 0.94f) {
                                    Haptics.tap()
                                    onFilters(filters.copy(list = if (on) null else l.name))
                                }
                                .background(bg, S16)
                                .border(1.5.dp, bd, S16)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Lucide.Folder, fg, size = 16.dp, strokeWidth = 2.4f)
                            T(l.name, sans(13.5f, W.Bold), color = fg, maxLines = 1)
                            T("${l.count}", sans(13.5f, W.Bold), Modifier.alpha(0.6f), color = fg)
                        }
                    }
                }
            }
        }

        item(key = "plan", contentType = "plan") {
            val shownList = rememberLast(filters.list)
            AnimatedVisibility(filters.list != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                HRow(8.dp, Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
                    val enabled = listTodo.isNotEmpty()
                    HRow(
                        6.dp,
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .alpha(if (enabled) 1f else 0.5f)
                            .press(enabled = enabled, scale = 0.96f) {
                                Haptics.tap()
                                onPlan(listTodo.take(8).map { it.id })
                            }
                            .gel(S12)
                            .padding(horizontal = 12.dp),
                    ) {
                        Spacer(Modifier.weight(1f))
                        Icon(Lucide.Sparkles, Color.White, size = 16.dp, strokeWidth = 2.4f)
                        T("Plan a day from “${shownList ?: ""}”", sans(13.5f, W.Bold), color = Color.White, maxLines = 1)
                        Spacer(Modifier.weight(1f))
                    }
                    Box(
                        Modifier
                            .size(40.dp)
                            .press(scale = 0.92f) {
                                Haptics.tap()
                                shownList?.let(onEditList)
                            }
                            .glass(S12),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.MoreHorizontal, c.ink2, size = 20.dp) }
                }
            }
        }

        // ── category chips ────────────────────────────────────────────────────
        if (chips.size > 1 || (tab == ListTab.todo && base.size > 1)) {
            item(key = "chips", contentType = "chips") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (tab == ListTab.todo && base.size > 1) {
                        val fg = if (nearest) Color.White else c.ink2
                        HRow(
                            6.dp,
                            Modifier
                                .press(scale = 0.94f) {
                                    Haptics.tap()
                                    toggleNear()
                                }
                                .let { if (nearest) it.background(c.accent, CircleShape) else it.glass(CircleShape) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            if (locStatus == LocStatus.asking) Spinner(fg, size = 16.dp)
                            else Icon(Lucide.LocateFixed, fg, size = 16.dp, strokeWidth = 2.4f)
                            T("Near me", sans(13.5f, W.Semibold), color = fg, maxLines = 1)
                        }
                    }
                    Chip(filters.categories.isEmpty(), { onFilters(filters.copy(categories = emptyList())) }) { fg ->
                        T("All", sans(13.5f, W.Semibold), color = fg, maxLines = 1)
                    }
                    chips.forEach { cat ->
                        Chip(cat.id in filters.categories, { toggleCat(cat.id) }) { fg ->
                            CatArt(cat.id, 17.dp, Modifier.padding(end = 4.dp))
                            T(cat.label, sans(13.5f, W.Semibold), color = fg, maxLines = 1)
                            T("${counts[cat.id] ?: 0}", sans(13.5f, W.Semibold), Modifier.padding(start = 6.dp).alpha(0.5f), color = fg)
                        }
                    }
                }
            }
        }

        item(key = "showing", contentType = "showing") {
            AnimatedVisibility(
                isFiltered && visible.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T("Showing ${visible.size} of ${base.size}", sans(12.5f), Modifier.weight(1f), color = c.ink3)
                    T("Clear all", sans(12.5f, W.Bold), Modifier.tapArea { onFilters(DEFAULT_FILTERS) }, color = c.accentInk)
                }
            }
            if (!(isFiltered && visible.isNotEmpty())) Spacer(Modifier.height(16.dp))
        }

        // ── cards / empty states ──────────────────────────────────────────────
        if (visible.isEmpty() && isFiltered && base.isNotEmpty()) {
            item(key = "nomatch", contentType = "empty") {
                Column(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .padding(top = 16.dp)
                        .fillMaxWidth()
                        .dashed(c.line, 28.dp)
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CatArt(Art.search, 52.dp)
                    T("No matches", sans(18f, W.Bold, tracking = TIGHT), Modifier.padding(top = 12.dp))
                    T(
                        "Try another search or loosen your filters.",
                        sans(14f).copy(textAlign = TextAlign.Center),
                        Modifier.padding(top = 4.dp).widthIn(max = 240.dp),
                        color = c.ink2,
                    )
                    Box(
                        Modifier
                            .padding(top = 16.dp)
                            .press(scale = 0.95f) { onFilters(DEFAULT_FILTERS) }
                            .inkFill(CircleShape)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) { T("Clear filters", sans(14f, W.Bold), color = c.paper) }
                }
            }
        } else if (visible.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                EmptyState(tab, items.isNotEmpty(), onAdd)
            }
        } else {
            items(visible, key = { it.id }, contentType = { "card" }) { item ->
                ItemCard(
                    item = item,
                    onOpen = onOpen,
                    onToggle = onToggle,
                    onDelete = onDelete,
                    owner = item.owner?.takeIf { it != me.id }?.let { profiles[it] },
                    distance = if (here != null) distanceTo(item, here) else null,
                    modifier = Modifier
                        .animateItem()
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                )
            }
        }
        if (visible.isNotEmpty() && tab == ListTab.todo) {
            item(key = "hint", contentType = "hint") {
                T(
                    "Swipe right when you've been · left to delete",
                    sans(12f).copy(textAlign = TextAlign.Center),
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, start = 16.dp, end = 16.dp),
                    color = c.ink3,
                )
            }
        }
    }
}

/** "To go / Been there" with a sliding surface pill. */
@Composable
private fun Segment(tab: ListTab, todo: Int, done: Int, onTab: (ListTab) -> Unit) {
    val c = Wl.c
    BoxWithConstraints(
        Modifier
            .padding(top = 20.dp)
            .fillMaxWidth()
            .background(c.paper2, S16)
            .padding(4.dp),
    ) {
        val w = maxWidth / 2
        val x by animateDpAsState(if (tab == ListTab.todo) 0.dp else w, framerSpring(500f, 38f), label = "seg")
        Box(
            Modifier
                .offset(x = x)
                .width(w)
                .height(44.dp)
                .card(S12),
        )
        Row(Modifier.fillMaxWidth()) {
            listOf(Triple(ListTab.todo, "To go", todo), Triple(ListTab.done, "Been there", done)).forEach { (id, label, n) ->
                val on = tab == id
                val fg by animateColorAsState(if (on) c.ink else c.ink3, tween(150), label = "fg")
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .tapArea { onTab(id) },
                    contentAlignment = Alignment.Center,
                ) {
                    T(
                        buildAnnotatedString {
                            append(label)
                            withStyle(SpanStyle(fontSize = 12.sp, fontWeight = W.Semibold, color = c.ink3)) { append("  $n") }
                        },
                        sans(14f, W.Bold),
                        color = fg,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchRow(tab: ListTab, filters: Filters, onFilters: (Filters) -> Unit, active: Int, onOpenFilters: () -> Unit) {
    val c = Wl.c
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    HRow(8.dp, Modifier.padding(top = 12.dp)) {
        Field(
            filters.query,
            { onFilters(filters.copy(query = it)) },
            placeholder = if (tab == ListTab.todo) "Search your list" else "Search places you’ve been",
            modifier = Modifier.weight(1f),
            height = 48.dp,
            endPadding = 40.dp,
            leading = { Icon(Lucide.Search, c.ink3, size = 18.dp) },
            trailing = {
                androidx.compose.animation.AnimatedVisibility(filters.query.isNotEmpty(), enter = fadeIn() + scaleIn(initialScale = 0.6f), exit = fadeOut() + scaleOut(targetScale = 0.6f)) {
                    Box(
                        Modifier
                            .padding(end = 10.dp)
                            .size(28.dp)
                            .background(c.paper2, CircleShape)
                            .tapArea { onFilters(filters.copy(query = "")) },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.X, c.ink2, size = 14.dp, strokeWidth = 2.8f) }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                focus.clearFocus()
            }),
        )
        Box {
            Box(
                Modifier
                    .size(48.dp)
                    .press(scale = 0.9f) {
                        Haptics.tap()
                        onOpenFilters()
                    }
                    .let { if (active > 0) it.inkFill(S16) else it.background(c.surface, S16).border(1.5.dp, c.line, S16) },
                contentAlignment = Alignment.Center,
            ) { Icon(Lucide.SlidersHorizontal, if (active > 0) c.paper else c.ink2, size = 19.dp) }
            val badge by animateFloatAsState(if (active > 0) 1f else 0f, framerSpring(500f, 30f), label = "badge")
            if (active > 0 || badge > 0.01f) {
                Badge(
                    active.coerceAtLeast(1),
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(6.dp, (-6).dp)
                        .graphicsLayer { scaleX = badge; scaleY = badge },
                )
            }
        }
    }
}


/** Category chip: ink pill when active, glass otherwise. */
@Composable
private fun Chip(active: Boolean, onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    val c = Wl.c
    val ink by animateFloatAsState(if (active) 1f else 0f, framerSpring(500f, 38f), label = "chip")
    val fg by animateColorAsState(if (active) c.paper else c.ink2, tween(150), label = "fg")
    Box(
        Modifier.press(scale = 0.94f) {
            Haptics.tap()
            onClick()
        },
    ) {
        if (ink < 1f) Box(Modifier.matchParentSize().glass(CircleShape))
        if (ink > 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { val k = 0.9f + 0.1f * ink; scaleX = k; scaleY = k; alpha = ink }
                    .background(c.ink, CircleShape),
            )
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            content(fg)
        }
    }
}


@Composable
private fun EmptyState(tab: ListTab, hasAny: Boolean, onAdd: () -> Unit) {
    val c = Wl.c
    val arts = if (tab == ListTab.todo) listOf(Art.cafe, Art.map, Art.activity, Art.nature, Art.food) else listOf(Art.flag, Art.camera, Art.other)
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .padding(top = 24.dp)
            .fillMaxWidth()
            .dashed(c.line, 28.dp)
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(bottom = 16.dp).width(160.dp).height(64.dp)) {
            arts.forEachIndexed { i, a ->
                // left = (i / (n-1)) * 80% + 4%, translateX -50%
                val leftFrac = (i.toFloat() / maxOf(arts.size - 1, 1)) * 0.8f + 0.04f
                CatArt(a, 38.dp, Modifier.offset(x = 160.dp * leftFrac - 19.dp, y = 8.dp))
            }
        }
        T(
            if (tab == ListTab.todo) (if (hasAny) "All explored!" else "Your list is empty") else "Nothing explored yet",
            sans(19f, W.Bold, tracking = TIGHT),
        )
        T(
            if (tab == ListTab.todo) "Add cafés, places and plans — you'll get a few picks every weekend."
            else "Tick off spots as you visit them and they’ll show up here.",
            sans(14f).copy(textAlign = TextAlign.Center),
            Modifier.padding(top = 6.dp).widthIn(max = 260.dp),
            color = c.ink2,
        )
        if (tab == ListTab.todo) {
            Box(
                Modifier
                    .padding(top = 20.dp)
                    .press(scale = 0.95f, onClick = onAdd)
                    .gel(CircleShape)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) { T("Add your first spot", sans(14f, W.Bold), color = Color.White) }
        }
    }
}
