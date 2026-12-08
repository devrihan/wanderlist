package com.devrihan.wanderlist.ui.sheets

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Ai
import com.devrihan.wanderlist.data.AiException
import com.devrihan.wanderlist.data.DayPlan
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.LatLng
import com.devrihan.wanderlist.data.PlanFrom
import com.devrihan.wanderlist.data.PlanRequest
import com.devrihan.wanderlist.data.PlanSpot
import com.devrihan.wanderlist.data.Transport
import com.devrihan.wanderlist.data.WEEKDAYS_LONG
import com.devrihan.wanderlist.data.catOf
import com.devrihan.wanderlist.logic.addDays
import com.devrihan.wanderlist.logic.distanceTo
import com.devrihan.wanderlist.logic.formatKm
import com.devrihan.wanderlist.logic.isClosedOn
import com.devrihan.wanderlist.logic.km
import com.devrihan.wanderlist.logic.mapsUrl
import com.devrihan.wanderlist.logic.posOf
import com.devrihan.wanderlist.logic.weekdayOf
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.Label
import com.devrihan.wanderlist.ui.Sheet
import com.devrihan.wanderlist.ui.SheetTitle
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.T1
import com.devrihan.wanderlist.ui.card
import com.devrihan.wanderlist.ui.cssLinear
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.gel
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.LucideIcon
import com.devrihan.wanderlist.ui.icons.Spinner
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.openUrl
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.shareText
import com.devrihan.wanderlist.ui.tapArea
import com.devrihan.wanderlist.ui.theme.TIGHT
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import com.devrihan.wanderlist.ui.theme.serif
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLEncoder

private val STARTS = listOf("9:00 AM", "11:00 AM", "2:00 PM", "5:00 PM")

private class TransportOption(val id: Transport, val label: String, val icon: LucideIcon)

private val TRANSPORTS = listOf(
    TransportOption(Transport.cab, "Cab / auto", Lucide.Car),
    TransportOption(Transport.transit, "Metro & walk", Lucide.TrainFront),
    TransportOption(Transport.own, "Own ride", Lucide.Route),
)
private const val MAX = 8

private val PLAN_GRADIENT = cssLinear(135f, 0f to Color(0xFFFF4F8B), 0.45f to Color(0xFFFF8AB3), 1f to Color(0xFFB794FF))

private data class DayOption(val label: String, val date: Long)

/** Today, plus the coming Saturday and Sunday. */
private fun dayOptions(now: Long): List<DayOption> {
    val out = mutableListOf(DayOption("Today", now))
    var k = 1
    while (k <= 7 && out.size < 3) {
        val d = addDays(now, k)
        val wd = weekdayOf(d)
        if (wd == 6 || wd == 0) out += DayOption(if (k == 1) "Tomorrow" else WEEKDAYS_LONG[wd], d)
        k++
    }
    return out
}

private class LastPlan(val key: String, val plan: DayPlan, val ids: List<String>, val day: Int)

// The last plan survives closing the sheet for this session.
private var lastPlan: LastPlan? = null

@Composable
fun PlanSheet(open: Boolean, initial: List<String>, items: List<Item>, here: LatLng?, now: Long, onClose: () -> Unit, onOpen: (Item) -> Unit) {
    val c = Wl.c
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ids by remember { mutableStateOf(emptyList<String>()) }
    val days = remember(now) { dayOptions(now) }
    var dayIdx by remember { mutableIntStateOf(0) }
    var start by remember { mutableStateOf(STARTS[1]) }
    var transport by remember { mutableStateOf(Transport.cab) }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var plan by remember { mutableStateOf<DayPlan?>(null) }

    val initialKey = initial.joinToString(",")
    LaunchedEffect(open, initialKey) {
        if (!open) return@LaunchedEffect
        error = null
        picking = false
        // Reopening with the same spots shows the plan made before.
        val lp = lastPlan
        if (lp != null && lp.key == initialKey) {
            ids = lp.ids
            plan = lp.plan
            dayIdx = lp.day
            return@LaunchedEffect
        }
        ids = initial.filter { id -> items.any { it.id == id } }.take(MAX)
        plan = null
        // Weekends by default when there's a weekend coming.
        val wd = weekdayOf(now)
        dayIdx = if (days.size > 1 && wd != 6 && wd != 0) 1 else 0
    }

    val byId = remember(items) { items.associateBy { it.id } }
    val chosen = ids.mapNotNull { byId[it] }
    val day = days[dayIdx.coerceAtMost(days.size - 1)]
    val weekday = weekdayOf(day.date)

    // Add-more list: closest to the chosen spots (or to you) first.
    val others = remember(items, ids, here) {
        val center = ids.mapNotNull { byId[it] }.firstNotNullOfOrNull { posOf(it) } ?: here
        items.filter { !it.done && it.id !in ids }.sortedBy { distanceTo(it, center) ?: 1e9 }
    }

    fun make() {
        if (chosen.isEmpty() || busy) return
        Haptics.tap()
        busy = true
        error = null
        val spots = chosen.map { i ->
            val p = posOf(i)
            PlanSpot(
                id = i.id,
                title = i.title,
                category = catOf(i.category).label,
                where = i.location?.takeIf { it.isNotEmpty() } ?: i.info?.address?.takeIf { it.isNotEmpty() } ?: "",
                hours = i.info?.hours,
                closedToday = if (isClosedOn(i, weekday)) true else null,
                bestTime = i.info?.bestTime,
                price = i.info?.price,
                lat = p?.lat,
                lng = p?.lng,
            )
        }
        // Straight-line distances between everything we can place.
        val placed = mutableListOf<Pair<String, LatLng>>()
        if (here != null) placed += "start" to here
        chosen.forEach { i -> posOf(i)?.let { placed += i.title to it } }
        val distances = if (placed.size > 1) buildMap<String, Double> {
            for (a in placed.indices) for (b in a + 1 until placed.size) put("${placed[a].first} → ${placed[b].first}", km(placed[a].second, placed[b].second))
        } else null
        val req = PlanRequest(
            day = "${WEEKDAYS_LONG[weekday]}${if (day.label == "Today") " (today)" else ""}",
            start = start,
            transport = transport.name,
            from = here?.let { PlanFrom("their current location", it.lat, it.lng) },
            spots = spots,
            distances = distances,
        )
        val idsNow = ids
        val dayNow = dayIdx
        scope.launch {
            try {
                val p = Ai.planDay(req)
                lastPlan = LastPlan(initialKey, p, idsNow, dayNow)
                plan = p
                Haptics.success()
            } catch (e: AiException) {
                error = e.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn’t reach the assistant"
            } finally {
                busy = false
            }
        }
    }

    fun routeUrl(p: DayPlan): String {
        val stops = p.stops.mapNotNull { byId[it.id] }
        if (stops.isEmpty()) return chosen.firstOrNull()?.let { mapsUrl(it) } ?: "https://www.google.com/maps"
        fun point(i: Item): String {
            val pos = posOf(i)
            return if (pos != null && i.geo?.approx != true) "${pos.lat},${pos.lng}"
            else listOfNotNull(i.title, i.location?.takeIf { it.isNotEmpty() } ?: i.info?.address).filter { it.isNotEmpty() }.joinToString(", ")
        }
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        val mode = if (transport == Transport.transit) "transit" else "driving"
        var q = "api=1&destination=${enc(point(stops.last()))}&travelmode=$mode"
        if (stops.size > 1) q += "&waypoints=${enc(stops.dropLast(1).joinToString("|") { point(it) })}"
        return "https://www.google.com/maps/dir/?${q.replace("%7C", "|")}"
    }

    fun share(p: DayPlan) {
        Haptics.tap()
        val lines = listOf("${p.title} — ${WEEKDAYS_LONG[weekday]}", p.summary, "") +
            p.stops.map { s -> "${s.time} · ${byId[s.id]?.title ?: ""}${if (s.note.isNotEmpty()) " — ${s.note}" else ""}" } +
            listOf("", "Planned with Wanderlist")
        val text = lines.filterIndexed { i, l -> l.isNotEmpty() || (i > 0 && lines[i - 1].isNotEmpty()) }.joinToString("\n")
        shareText(context, p.title, text)
    }

    Sheet(
        open = open,
        onClose = onClose,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                SheetTitle(if (plan != null) "Your " else "Plan a ", "day")
                if (plan != null) {
                    Row(
                        Modifier.tapArea {
                            Haptics.tap()
                            plan = null
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Lucide.ArrowLeft, c.accentInk, size = 16.dp)
                        T("Change", sans(13f, W.Bold), color = c.accentInk)
                    }
                }
            }
        },
    ) {
        AnimatedContent(
            targetState = plan,
            contentKey = { it != null },
            transitionSpec = {
                val toPlan = targetState != null
                (fadeIn(tween(200)) + slideInHorizontally(tween(250)) { if (toPlan) 60 else -60 }) togetherWith
                    (fadeOut(tween(150)) + slideOutHorizontally(tween(150)) { if (toPlan) -60 else 60 })
            },
            label = "plan",
        ) { p ->
            if (p != null) {
                Column(Modifier.padding(top = 8.dp, bottom = 12.dp)) {
                    PlanView(p, byId, onOpen, fromYou = here != null)
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val r16 = RoundedCornerShape(16.dp)
                        BigButton(
                            Modifier.weight(1f).press {
                                Haptics.tap()
                                openUrl(context, routeUrl(p))
                            }.inkFill(r16),
                        ) {
                            Icon(Lucide.Map, c.paper, size = 16.dp)
                            T("Route in Maps", sans(14f, W.Bold), color = c.paper)
                        }
                        BigButton(Modifier.weight(1f).press { share(p) }.background(c.accent.copy(alpha = 0.10f), r16)) {
                            Icon(Lucide.Share2, c.accentInk, size = 16.dp)
                            T("Share", sans(14f, W.Bold), color = c.accentInk)
                        }
                    }
                    Row(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 12.dp)
                            .tapArea(enabled = !busy) { make() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (busy) Spinner(c.ink3, size = 14.dp) else Icon(Lucide.Sparkles, c.ink3, size = 14.dp)
                        T("Try another plan", sans(13f, W.Semibold), color = c.ink3)
                    }
                    error?.let {
                        T(it, sans(12.5f).copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(top = 8.dp), color = c.red600)
                    }
                }
            } else {
                Column(Modifier.padding(top = 8.dp, bottom = 12.dp)) {
                    // spots
                    Label("Spots · ${chosen.size}/$MAX")
                    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in chosen) key(i.id) {
                            SpotRow(i, here, weekday) {
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .background(c.paper2, CircleShape)
                                        .tapArea {
                                            Haptics.tap()
                                            ids = ids - i.id
                                        },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Lucide.X, c.ink3, size = 16.dp) }
                            }
                        }
                    }
                    if (chosen.size < MAX && others.isNotEmpty()) {
                        Row(
                            Modifier
                                .padding(top = 8.dp)
                                .fillMaxWidth()
                                .tapArea {
                                    Haptics.tap()
                                    picking = !picking
                                }
                                .dashedBorder(c.line, 16.dp)
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Lucide.Plus, c.ink2, size = 16.dp)
                            T(
                                if (picking) "Done adding" else if (chosen.isNotEmpty()) "Add more spots" else "Pick spots",
                                sans(13.5f, W.Semibold),
                                color = c.ink2,
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = picking,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column(
                            Modifier
                                .padding(top = 8.dp)
                                .heightIn(max = 288.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val full = chosen.size >= MAX
                            for (i in others) key(i.id) {
                                Box(
                                    Modifier
                                        .graphicsLayer { alpha = if (full) 0.4f else 1f }
                                        .tapArea(enabled = !full) {
                                            Haptics.tap()
                                            ids = ids + i.id
                                        },
                                ) {
                                    SpotRow(i, here, weekday) {
                                        Box(
                                            Modifier.size(32.dp).background(c.accent.copy(alpha = 0.10f), CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) { Icon(Lucide.Plus, c.accentInk, size = 16.dp) }
                                    }
                                }
                            }
                        }
                    }

                    // when
                    Label("When", Modifier.padding(top = 20.dp))
                    Segment(days.map { it.label }, dayIdx) { dayIdx = it }
                    Box(Modifier.padding(top = 8.dp)) {
                        Segment(STARTS, STARTS.indexOf(start)) { start = STARTS[it] }
                    }

                    // getting around
                    Label("Getting around", Modifier.padding(top = 20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (t in TRANSPORTS) {
                            val on = transport == t.id
                            val shape = RoundedCornerShape(16.dp)
                            Column(
                                Modifier
                                    .weight(1f)
                                    .tapArea {
                                        Haptics.tap()
                                        transport = t.id
                                    }
                                    .let { if (on) it.inkFill(shape) else it.background(c.surface, shape) }
                                    .border(1.5.dp, if (on) c.ink else c.line, shape)
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val fg = if (on) c.paper else c.ink2
                                Icon(t.icon, fg, size = 20.dp)
                                T(t.label, sans(12.5f, W.Semibold), color = fg)
                            }
                        }
                    }

                    error?.let {
                        T(it, sans(13f).copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(top = 20.dp), color = c.red600)
                    }

                    val enabled = chosen.isNotEmpty() && !busy
                    BigButton(
                        Modifier
                            .padding(top = 20.dp)
                            .fillMaxWidth()
                            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
                            .press(enabled = enabled) { make() }
                            .gel(RoundedCornerShape(16.dp))
                            .height(56.dp),
                    ) {
                        if (busy) Spinner(Color.White, size = 20.dp) else Icon(Lucide.Sparkles, Color.White, size = 20.dp)
                        T(
                            when {
                                busy -> "Planning your day…"
                                chosen.size == 1 -> "Plan around this spot"
                                else -> "Plan my day with ${chosen.size} spots"
                            },
                            sans(16f, W.Bold),
                            color = Color.White,
                        )
                    }
                    T(
                        "AI plan from your spots’ details${if (here != null) " and where you are" else ""} · check timings before you go",
                        sans(11.5f).copy(textAlign = TextAlign.Center),
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = c.ink3,
                    )
                }
            }
        }
    }
}

@Composable
private fun BigButton(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.height(48.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** `border-[1.5px] border-dashed border-line` */
private fun Modifier.dashedBorder(color: Color, radius: androidx.compose.ui.unit.Dp, width: androidx.compose.ui.unit.Dp = 1.5.dp): Modifier = drawBehind {
    val w = width.toPx()
    val r = radius.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(r, r),
        style = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(w * 3, w * 3))),
    )
}

@Composable
private fun PlanView(plan: DayPlan, byId: Map<String, Item>, onOpen: (Item) -> Unit, fromYou: Boolean) {
    val c = Wl.c
    Column {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(PLAN_GRADIENT)
                .padding(16.dp),
        ) {
            T(plan.title, serif(26f, lineHeight = 1.25f), color = Color.White)
            if (plan.summary.isNotEmpty()) {
                T(plan.summary, sans(13.5f), Modifier.padding(top = 4.dp).graphicsLayer { alpha = 0.9f }, color = Color.White)
            }
        }

        Column(Modifier.padding(top = 16.dp)) {
            val stops = plan.stops
            stops.forEachIndexed { n, s ->
                val item = byId[s.id] ?: return@forEachIndexed
                key(s.id) {
                    val last = n == stops.size - 1
                    val appear = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        delay(n * 60L)
                        appear.animateTo(1f, framerSpring(300f, 30f))
                    }
                    val dy = with(LocalDensity.current) { 10.dp.toPx() }
                    val lineColor = c.line
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = appear.value.coerceIn(0f, 1f)
                                translationY = (1f - appear.value) * dy
                            }
                            .drawBehind {
                                if (!last) {
                                    val px = 1.dp.toPx()
                                    drawRoundRect(
                                        lineColor,
                                        topLeft = Offset(23 * px, 48 * px),
                                        size = Size(2 * px, size.height - 48 * px),
                                        cornerRadius = CornerRadius(px, px),
                                    )
                                }
                            }
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(48.dp).background(c.tint(item.category), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                            CatArt(item.category, 28.dp)
                        }
                        Column(Modifier.weight(1f)) {
                            val travel = s.travel?.takeIf { it.isNotEmpty() }
                            if (travel != null && n > 0) T("↓ $travel", sans(11.5f, W.Semibold), Modifier.padding(bottom = 4.dp), color = c.ink3)
                            if (travel != null && n == 0 && fromYou) T("$travel from you", sans(11.5f, W.Semibold), Modifier.padding(bottom = 4.dp), color = c.ink3)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                T(s.time, sans(13f, W.Extrabold), color = c.accentInk)
                                if (s.stay.isNotEmpty()) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Lucide.Clock, c.ink3, size = 12.dp)
                                        T(s.stay, sans(11.5f, W.Semibold), color = c.ink3)
                                    }
                                }
                            }
                            T(item.title, sans(16f, W.Bold, lineHeight = 1.375f, tracking = TIGHT), Modifier.tapArea { onOpen(item) })
                            if (s.note.isNotEmpty()) T(s.note, sans(13f), Modifier.padding(top = 2.dp), color = c.ink2)
                        }
                    }
                }
            }
        }

        if (plan.skipped.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(c.paper2, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                T("LEFT OUT", sans(12f, W.Bold, tracking = 0.08f), Modifier.padding(bottom = 4.dp), color = c.ink3)
                for (s in plan.skipped) {
                    T(
                        buildAnnotatedString {
                            pushStyle(SpanStyle(fontWeight = W.Bold, color = c.ink))
                            append(byId[s.id]?.title ?: "")
                            pop()
                            append(" — ${s.reason}")
                        },
                        sans(13f),
                        color = c.ink2,
                    )
                }
            }
        }

        if (plan.tips.isNotEmpty()) {
            Column(Modifier.padding(top = 12.dp).padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (t in plan.tips) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Lucide.Check, c.accent, Modifier.padding(top = 2.dp), size = 14.dp, strokeWidth = 3f)
                        T(t, sans(13f), color = c.ink2)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotRow(item: Item, here: LatLng?, weekday: Int, trailing: @Composable () -> Unit) {
    val c = Wl.c
    val cat = catOf(item.category)
    val d = distanceTo(item, here)
    val closed = isClosedOn(item, weekday)
    Row(
        Modifier
            .fillMaxWidth()
            .card(RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(40.dp).background(c.tint(item.category), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            CatArt(item.category, 24.dp)
        }
        Column(Modifier.weight(1f)) {
            T1(item.title, sans(14.5f, W.Bold))
            val base = listOfNotNull(d?.let { formatKm(it) }, item.location?.takeIf { it.isNotEmpty() }).joinToString(" · ").ifEmpty { cat.label }
            T(
                buildAnnotatedString {
                    append(base)
                    if (closed) {
                        pushStyle(SpanStyle(fontWeight = W.Semibold, color = c.amberChipText))
                        append(" · Closed that day")
                        pop()
                    }
                },
                sans(12f),
                color = c.ink3,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

@Composable
private fun Segment(options: List<String>, value: Int, onChange: (Int) -> Unit) {
    val c = Wl.c
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.paper2, RoundedCornerShape(16.dp))
            .padding(4.dp),
    ) {
        options.forEachIndexed { i, o ->
            val on = value == i
            val shape = RoundedCornerShape(12.dp)
            Box(
                Modifier
                    .weight(1f)
                    .let { if (on) it.card(shape) else it }
                    .tapArea {
                        Haptics.tap()
                        onChange(i)
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { T1(o, sans(13f, W.Bold), color = if (on) c.ink else c.ink3) }
        }
    }
}
