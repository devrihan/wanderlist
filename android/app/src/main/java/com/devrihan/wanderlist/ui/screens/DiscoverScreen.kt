package com.devrihan.wanderlist.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Discover
import com.devrihan.wanderlist.data.Rec
import com.devrihan.wanderlist.data.RecGroup
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Field
import com.devrihan.wanderlist.ui.HRow
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.T1
import com.devrihan.wanderlist.ui.card
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.glass
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.Spinner
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.tapArea
import com.devrihan.wanderlist.ui.theme.TIGHT
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import com.devrihan.wanderlist.ui.theme.serif

/** How many spots each section shows on the "All" view before "See all". */
private const val PREVIEW = 4

private val SUBTITLE = mapOf(
    RecGroup.cafes to "Coffee, bakes and long chats",
    RecGroup.eateries to "Institutions and new favourites",
    RecGroup.dishes to "The dish — and where to eat it",
    RecGroup.bars to "Craft beer, cocktails and old pubs",
    RecGroup.attractions to "Palaces, temples and landmarks",
    RecGroup.museums to "Art, science and history",
    RecGroup.outdoors to "Gardens, lakes and green escapes",
    RecGroup.rides to "Breakfast rides around the city · road km",
    RecGroup.markets to "Old bazaars and bargains",
    RecGroup.experiences to "Shows, fairs and weekend plans",
)

private fun ago(ms: Long, now: Long): String {
    val d = (now - ms) / 86_400_000L
    return when {
        d < 1 -> "today"
        d < 2 -> "yesterday"
        d < 30 -> "$d days ago"
        else -> "${d / 30} month${if (d >= 60) "s" else ""} ago"
    }
}

/**
 * Bengaluru's best spots by section. Tap a card for its guide; "+" adds it to your list;
 * refresh looks for new and trending places.
 */
@Composable
fun DiscoverScreen(
    savedKeys: Set<String>,
    now: Long,
    refreshing: Boolean,
    onRefresh: (RecGroup?) -> Unit,
    onOpen: (Rec) -> Unit,
    onAdd: (Rec) -> Unit,
    state: LazyListState,
) {
    val c = Wl.c
    var group by rememberSaveable { mutableStateOf<RecGroup?>(null) }
    var newOnly by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val all = Discover.all
    val isNew: (Rec) -> Boolean = { it.foundAt > 0 && now - it.foundAt < Discover.NEW_MS }
    val fresh = remember(all, now) { all.filter(isNew) }
    val counts = remember(all) { all.groupingBy { it.group }.eachCount() }
    val q = query.trim().lowercase()
    val matches = remember(all, q, group, newOnly) {
        all.filter { r ->
            (group == null || r.group == group) && (!newOnly || isNew(r)) &&
                (q.isEmpty() || listOfNotNull(r.name, r.spot, r.area, r.tag, r.about, r.group.label).any { it.lowercase().contains(q) })
        }
    }
    val sectioned = group == null && !newOnly && q.isEmpty()
    val added: (Rec) -> Boolean = { Discover.key(it.title) in savedKeys }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp

    LazyColumn(state = state, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(top = top, bottom = 144.dp)) {
        item(key = "header", contentType = "header") {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    HRow(6.dp, Modifier.glass(CircleShape).padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)) {
                        Icon(Lucide.MapPin, c.accent, size = 16.dp, strokeWidth = 2.5f)
                        T(Discover.CITY, sans(12.5f, W.Semibold), color = c.ink2)
                    }
                    Spacer(Modifier.weight(1f))
                    HRow(
                        6.dp,
                        Modifier
                            .height(40.dp)
                            .press(enabled = !refreshing, scale = 0.94f) {
                                Haptics.tap()
                                onRefresh(group)
                            }
                            .glass(CircleShape)
                            .padding(horizontal = 14.dp),
                    ) {
                        if (refreshing) Spinner(c.accent, size = 16.dp, strokeWidth = 2.4f)
                        else Icon(Lucide.RefreshCw, c.accent, size = 16.dp, strokeWidth = 2.4f)
                        T(
                            if (refreshing) "Looking…" else if (group != null) "What’s new" else "Refresh",
                            sans(13f, W.Bold),
                            color = c.ink2,
                        )
                    }
                }
                T("Discover", sans(40f, W.Extrabold, lineHeight = 1.02f, tracking = -0.035f), Modifier.padding(top = 24.dp))
                T("Bengaluru", serif(50f, italic = true, lineHeight = 1.02f, tracking = -0.01f), color = c.accent)
                val updated = Discover.refreshedAt
                T(
                    "${all.size} top spots" + if (updated > 0) " · updated ${ago(updated, now)}" else " · tap Refresh for what’s new",
                    sans(14f),
                    Modifier.padding(top = 8.dp),
                    color = c.ink2,
                )
                SearchField(query) { query = it }
            }
        }

        // section chips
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
                Chip(group == null && !newOnly, {
                    group = null
                    newOnly = false
                }) { fg -> T("All", sans(13.5f, W.Semibold), color = fg, maxLines = 1) }
                if (fresh.isNotEmpty()) {
                    Chip(newOnly, {
                        newOnly = !newOnly
                        group = null
                    }) { fg ->
                        Icon(Lucide.Sparkles, if (newOnly) fg else c.accent, size = 15.dp, strokeWidth = 2.4f)
                        T("New", sans(13.5f, W.Semibold), Modifier.padding(start = 6.dp), color = fg, maxLines = 1)
                        T("${fresh.size}", sans(13.5f, W.Semibold), Modifier.padding(start = 6.dp).graphicsLayer { alpha = 0.5f }, color = fg)
                    }
                }
                for (g in RecGroup.entries) {
                    Chip(group == g, {
                        group = if (group == g) null else g
                        newOnly = false
                    }) { fg ->
                        CatArt(g.category, 17.dp, Modifier.padding(end = 6.dp))
                        T(g.label, sans(13.5f, W.Semibold), color = fg, maxLines = 1)
                        T("${counts[g] ?: 0}", sans(13.5f, W.Semibold), Modifier.padding(start = 6.dp).graphicsLayer { alpha = 0.5f }, color = fg)
                    }
                }
            }
        }

        if (sectioned) {
            if (fresh.isNotEmpty()) {
                item(key = "h:new", contentType = "head") {
                    SectionHead("New & trending", "Found ${ago(fresh.maxOf { it.foundAt }, now)}", fresh.size) { newOnly = true }
                }
                items(fresh.take(PREVIEW), key = { "new:" + it.id }, contentType = { "card" }) { r ->
                    RecCard(r, true, added(r), { onOpen(r) }, { onAdd(r) })
                }
            }
            for (g in RecGroup.entries) {
                val list = all.filter { it.group == g && !isNew(it) }
                if (list.isEmpty()) continue
                item(key = "h:" + g.name, contentType = "head") {
                    SectionHead(g.label, SUBTITLE[g] ?: "", counts[g] ?: list.size) { group = g }
                }
                items(list.take(PREVIEW), key = { it.id }, contentType = { "card" }) { r ->
                    RecCard(r, false, added(r), { onOpen(r) }, { onAdd(r) })
                }
            }
        } else {
            item(key = "showing", contentType = "showing") {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(
                        group?.let { SUBTITLE[it] } ?: if (newOnly) "Found by your refreshes" else "${matches.size} match${if (matches.size == 1) "" else "es"}",
                        sans(12.5f),
                        Modifier.weight(1f),
                        color = c.ink3,
                    )
                    T("Clear", sans(12.5f, W.Bold), Modifier.tapArea {
                        group = null
                        newOnly = false
                        query = ""
                    }, color = c.accentInk)
                }
            }
            if (matches.isEmpty()) {
                item(key = "none", contentType = "empty") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        T("Nothing here yet", sans(16f, W.Bold))
                        T(
                            "Try another word — or tap Refresh to look for new spots.",
                            sans(13.5f).copy(textAlign = TextAlign.Center),
                            Modifier.padding(top = 4.dp),
                            color = c.ink2,
                        )
                    }
                }
            }
            items(matches, key = { it.id }, contentType = { "card" }) { r ->
                RecCard(r, isNew(r), added(r), { onOpen(r) }, { onAdd(r) })
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val c = Wl.c
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    Field(
        query,
        onChange,
        placeholder = "Search cafés, dosa, lakes…",
        modifier = Modifier.padding(top = 16.dp),
        height = 48.dp,
        endPadding = 40.dp,
        leading = { Icon(Lucide.Search, c.ink3, size = 18.dp) },
        trailing = {
            AnimatedVisibility(query.isNotEmpty(), enter = fadeIn() + scaleIn(initialScale = 0.6f), exit = fadeOut() + scaleOut(targetScale = 0.6f)) {
                Box(
                    Modifier
                        .padding(end = 10.dp)
                        .size(28.dp)
                        .background(c.paper2, CircleShape)
                        .tapArea { onChange("") },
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
}

@Composable
private fun SectionHead(title: String, subtitle: String, count: Int, onAll: () -> Unit) {
    val c = Wl.c
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 24.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(Modifier.weight(1f)) {
            T(title, sans(19f, W.Bold, tracking = TIGHT))
            if (subtitle.isNotEmpty()) T(subtitle, sans(12.5f), color = c.ink3)
        }
        if (count > PREVIEW) {
            HRow(
                2.dp,
                Modifier.tapArea {
                    Haptics.tap()
                    onAll()
                }.padding(start = 8.dp, bottom = 2.dp),
            ) {
                T("See all $count", sans(12.5f, W.Bold), color = c.accentInk)
                Icon(Lucide.ChevronRight, c.accentInk, size = 14.dp, strokeWidth = 2.6f)
            }
        }
    }
}

@Composable
private fun RecCard(r: Rec, isNew: Boolean, added: Boolean, onOpen: () -> Unit, onAdd: () -> Unit) {
    val c = Wl.c
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .press(scale = 0.98f) {
                Haptics.tap()
                onOpen()
            }
            .card(RoundedCornerShape(22.dp))
            .padding(start = 12.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).background(c.tint(r.category), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            CatArt(r.category, 30.dp)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T1(r.name, sans(15.5f, W.Bold, tracking = TIGHT), Modifier.weight(1f, fill = false))
                if (isNew) {
                    T(
                        "NEW",
                        sans(9.5f, W.Bold, tracking = 0.08f),
                        Modifier.padding(start = 6.dp).background(c.accent, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp),
                        color = Color.White,
                    )
                }
            }
            val where = buildList {
                r.spot?.let { add("at $it") }
                add(r.area)
                r.km?.let { add("≈$it km") }
            }.joinToString(" · ")
            T1(where, sans(12.5f, W.Semibold), Modifier.padding(top = 1.dp), color = c.ink2)
            T(r.about, sans(12.5f, lineHeight = 1.4f), Modifier.padding(top = 3.dp), color = c.ink3, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            r.tag?.takeIf { it.isNotBlank() }?.let {
                T1(it, sans(11.5f, W.Bold), Modifier.padding(top = 5.dp).background(c.paper2, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), color = c.catInk(r.category))
            }
        }
        val bg by animateColorAsState(if (added) c.emerald50 else c.accent.copy(alpha = 0.12f), tween(150), label = "addBg")
        Box(
            Modifier
                .size(40.dp)
                .press(enabled = !added, scale = 0.88f) {
                    Haptics.success()
                    onAdd()
                }
                .background(bg, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (added) Icon(Lucide.Check, c.emerald700, size = 18.dp, strokeWidth = 2.8f)
            else Icon(Lucide.Plus, c.accentInk, size = 20.dp, strokeWidth = 2.6f)
        }
    }
}

/** Section chip: ink pill when active, glass otherwise. */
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
