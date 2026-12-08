package com.devrihan.wanderlist.ui.sheets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.CATEGORIES
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.logic.DEFAULT_FILTERS
import com.devrihan.wanderlist.logic.Filters
import com.devrihan.wanderlist.logic.SORTS
import com.devrihan.wanderlist.logic.activeCount
import com.devrihan.wanderlist.ui.Avatar
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.HRow
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.Label
import com.devrihan.wanderlist.ui.Sheet
import com.devrihan.wanderlist.ui.SheetTitle
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.WlSwitch
import com.devrihan.wanderlist.ui.card
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.tapArea
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans

private val S22 = RoundedCornerShape(22.dp)
private val S16 = RoundedCornerShape(16.dp)

@Composable
fun FilterSheet(
    open: Boolean,
    onClose: () -> Unit,
    filters: Filters,
    onChange: (Filters) -> Unit,
    resultCount: Int,
    people: List<Profile>,
    me: String,
) {
    val c = Wl.c
    val set: (Filters) -> Unit = {
        Haptics.tap()
        onChange(it)
    }
    val active = activeCount(filters)

    Sheet(
        open = open,
        onClose = onClose,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SheetTitle("Filter ", "& sort", Modifier.weight(1f))
                if (active > 0) {
                    T(
                        "Reset",
                        sans(13f, W.Bold),
                        Modifier.tapArea { set(DEFAULT_FILTERS.copy(query = filters.query)) },
                        color = c.accentInk,
                    )
                }
            }
        },
    ) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            // sort
            Column {
                Label("Sort by")
                Column(Modifier.fillMaxWidth().card(S22).clip(S22)) {
                    SORTS.forEachIndexed { i, s ->
                        val on = filters.sort == s.id
                        Column {
                            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line.copy(alpha = c.line.alpha * 0.7f)))
                            HRow(
                                12.dp,
                                Modifier
                                    .fillMaxWidth()
                                    .tapArea { set(filters.copy(sort = s.id)) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    T(s.label, sans(15f, W.Bold), color = if (on) c.ink else c.ink2)
                                    T(s.hint, sans(12.5f), color = c.ink3)
                                }
                                val ring by animateColorAsState(if (on) c.accent else c.line, tween(200), label = "ring")
                                val dot by animateFloatAsState(if (on) 1f else 0f, framerSpring(500f, 34f), label = "dot")
                                Box(Modifier.size(24.dp).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot }
                                            .background(c.accent, CircleShape),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // categories
            Column {
                Label("Categories" + if (filters.categories.isNotEmpty()) " · ${filters.categories.size}" else "")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CATEGORIES.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { cat ->
                                val on = cat.id in filters.categories
                                val bg by animateColorAsState(if (on) c.tint(cat.id) else c.surface, tween(150), label = "bg")
                                val bd by animateColorAsState(if (on) c.catInk(cat.id) else c.line, tween(150), label = "bd")
                                val fg by animateColorAsState(if (on) c.catInk(cat.id) else c.ink2, tween(150), label = "fg")
                                val sc by animateFloatAsState(if (on) 1.15f else 1f, framerSpring(500f, 30f), label = "sc")
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .press(scale = 0.94f) {
                                            set(
                                                filters.copy(
                                                    categories = if (on) filters.categories - cat.id else filters.categories + cat.id,
                                                ),
                                            )
                                        }
                                        .background(bg, S16)
                                        .border(1.5.dp, bd, S16)
                                        .padding(horizontal = 8.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(Modifier.height(24.dp).graphicsLayer { scaleX = sc; scaleY = sc }, contentAlignment = Alignment.Center) {
                                        CatArt(cat.id, 22.dp)
                                    }
                                    T(cat.label, sans(13f, W.Semibold), color = fg)
                                }
                            }
                        }
                    }
                }
            }

            // added by
            if (people.size > 1) {
                Column {
                    Label("Added by" + if (filters.owners.isNotEmpty()) " · ${filters.owners.size}" else "")
                    Row(
                        Modifier
                            .bleed(24.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        people.forEach { p ->
                            val on = p.id in filters.owners
                            val pill = CircleShape
                            HRow(
                                8.dp,
                                Modifier
                                    .press(scale = 0.92f) {
                                        set(filters.copy(owners = if (on) filters.owners - p.id else filters.owners + p.id))
                                    }
                                    .let {
                                        if (on) it.inkFill(pill).border(1.5.dp, c.ink, pill)
                                        else it.background(c.surface, pill).border(1.5.dp, c.line, pill)
                                    }
                                    .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                            ) {
                                Avatar(p, 28.dp)
                                T(if (p.id == me) "Me" else "@${p.username}", sans(13.5f, W.Bold), color = if (on) c.paper else c.ink2, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // has a location
            HRow(
                14.dp,
                Modifier
                    .fillMaxWidth()
                    .card(S22)
                    .tapArea { set(filters.copy(withLocation = !filters.withLocation)) }
                    .padding(16.dp),
            ) {
                Box(Modifier.size(40.dp).background(c.paper2, S16), contentAlignment = Alignment.Center) {
                    Icon(Lucide.MapPin, c.ink2, size = 18.dp)
                }
                Column(Modifier.weight(1f)) {
                    T("Has a location", sans(15f, W.Bold))
                    T("Only spots you've added an address for", sans(12.5f), color = c.ink3)
                }
                WlSwitch(filters.withLocation, null)
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .press(onClick = onClose)
                    .inkFill(S16),
                contentAlignment = Alignment.Center,
            ) {
                T("Show $resultCount ${if (resultCount == 1) "spot" else "spots"}", sans(16f, W.Bold), color = c.paper)
            }
        }
    }
}

/** `-mx-N`: let a scrolling row reach the sheet's edges. */
private fun Modifier.bleed(by: androidx.compose.ui.unit.Dp) = layout { measurable, constraints ->
    val extra = if (constraints.hasBoundedWidth) (by * 2).roundToPx() else 0
    val p = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra, minWidth = constraints.minWidth + extra))
    layout(p.width - extra, p.height) { p.place(-extra / 2, 0) }
}
