package com.devrihan.wanderlist.ui.sheets

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Ai
import com.devrihan.wanderlist.data.AiException
import com.devrihan.wanderlist.data.CategoryId
import com.devrihan.wanderlist.data.SavedTrip
import com.devrihan.wanderlist.data.TripDay
import com.devrihan.wanderlist.data.TripPlan
import com.devrihan.wanderlist.data.TripRequest
import com.devrihan.wanderlist.data.TripStop
import com.devrihan.wanderlist.logic.addDays
import com.devrihan.wanderlist.logic.cal
import com.devrihan.wanderlist.logic.startOfDay
import com.devrihan.wanderlist.logic.weekdayOf
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Field
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.ItemDraft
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
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val MAX_DAYS = 7
private const val MAX_PEOPLE = 20
private val TRIP_GRADIENT = cssLinear(135f, 0f to Color(0xFF7C5CFF), 0.5f to Color(0xFFFF6FA5), 1f to Color(0xFFFFB36B))
private val VIBES = listOf("Food", "Cafés", "Culture", "Nature", "Shopping", "Relaxed", "Adventure")

/** Budget buckets, as the server sums them. */
private class Bucket(val key: String, val label: String, val color: Color)

private val BUCKETS = listOf(
    Bucket("food", "Food & cafés", Color(0xFFFF8A4C)),
    Bucket("fun", "Places & activities", Color(0xFF2FB67C)),
    Bucket("local", "Local cabs & autos", Color(0xFFF2B33D)),
)

private val inr = NumberFormat.getIntegerInstance(Locale("en", "IN"))
fun rupees(n: Int) = "₹" + inr.format(n)

private fun dayDiff(a: Long, b: Long) = ((startOfDay(b) - startOfDay(a)) / 86_400_000.0).roundToInt()

private fun fmt(pattern: String, ms: Long) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ms))

/** The coming Saturday (or tomorrow, if today is Saturday). */
private fun nextSaturday(now: Long): Long {
    var d = startOfDay(addDays(now, 1))
    while (weekdayOf(d) != 6) d = addDays(d, 1)
    return d
}

private fun catOfKind(kind: String): CategoryId? = when (kind) {
    "food" -> CategoryId.food
    "cafe" -> CategoryId.cafe
    "sight", "shopping" -> CategoryId.place
    "activity" -> CategoryId.activity
    else -> null
}

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

/** "Name, full address" finds the exact place on Google Maps; the city is added when the address lacks it. */
private fun placeQuery(s: TripStop, req: TripRequest): String {
    val addr = s.address.takeIf { it.isNotEmpty() } ?: req.to
    val city = if (addr.contains(req.to, ignoreCase = true)) "" else ", ${req.to}"
    return "${s.name}, $addr$city"
}

@Composable
fun TripSheet(
    open: Boolean,
    now: Long,
    /** The saved plan to show, or null for a new trip. */
    trip: SavedTrip?,
    /** Changes every time the sheet is opened, so it loads [trip] (or starts fresh). */
    openKey: Int,
    onClose: () -> Unit,
    onSave: (ItemDraft) -> Unit,
    onKeep: (SavedTrip) -> Unit,
    onDelete: (SavedTrip) -> Unit,
) {
    val c = Wl.c
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    val firstSat = remember(now) { nextSaturday(now) }
    var start by remember { mutableStateOf<Long?>(firstSat) }
    var end by remember { mutableStateOf<Long?>(addDays(firstSat, 1)) }
    var people by remember { mutableIntStateOf(2) }
    var budgetText by remember { mutableStateOf("") }
    var travelText by remember { mutableStateOf("") }
    var hotelText by remember { mutableStateOf("") }
    var vibes by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    var req by remember { mutableStateOf<TripRequest?>(null) }
    var plan by remember { mutableStateOf<TripPlan?>(null) }
    var planStart by remember { mutableLongStateOf(firstSat) }
    // the saved copy this plan belongs to, if any
    var savedId by remember { mutableStateOf<String?>(null) }
    var savedAt by remember { mutableLongStateOf(0L) }
    var name by remember { mutableStateOf("") }
    // bumps on every open, so a plan still loading for an older open is dropped
    var gen by remember { mutableIntStateOf(0) }

    LaunchedEffect(openKey) {
        if (openKey == 0) return@LaunchedEffect
        gen++
        busy = false
        error = null
        hint = null
        val t = trip
        savedId = t?.id
        savedAt = t?.savedAt ?: 0L
        name = t?.name ?: ""
        req = t?.req
        plan = t?.plan
        planStart = t?.start ?: firstSat
        from = t?.req?.from ?: ""
        to = t?.req?.to ?: ""
        start = t?.start ?: firstSat
        end = t?.let { addDays(it.start, (it.req.dates.size - 1).coerceAtLeast(0)) } ?: addDays(firstSat, 1)
        people = t?.req?.people ?: 2
        budgetText = t?.req?.budget?.toString() ?: ""
        travelText = t?.req?.travel?.toString() ?: ""
        hotelText = t?.req?.hotel?.toString() ?: ""
        vibes = t?.req?.style?.split(", ")?.filter { it in VIBES }?.toSet() ?: emptySet()
    }

    val budget = budgetText.toIntOrNull()?.takeIf { it > 0 }
    val travel = travelText.toIntOrNull()?.takeIf { it > 0 }
    val hotel = hotelText.toIntOrNull()?.takeIf { it > 0 }
    val left = budget?.let { it - (travel ?: 0) - (hotel ?: 0) }
    val days = start?.let { s -> List(dayDiff(s, end ?: s) + 1) { addDays(s, it) } } ?: emptyList()

    fun saved(r: TripRequest, p: TripPlan, first: Long) = SavedTrip(
        id = savedId ?: java.util.UUID.randomUUID().toString(),
        name = name.trim().ifEmpty { "${r.to} plan" },
        start = first,
        req = r,
        plan = p,
        savedAt = savedAt.takeIf { it > 0 } ?: System.currentTimeMillis(),
    )

    fun keep(r: TripRequest, p: TripPlan) {
        Haptics.success()
        val t = saved(r, p, planStart)
        savedId = t.id
        savedAt = t.savedAt
        name = t.name
        onKeep(t)
    }

    fun run(r: TripRequest, first: Long) {
        if (busy) return
        Haptics.tap()
        busy = true
        error = null
        val g = gen
        scope.launch {
            try {
                val p = Ai.planTrip(r)
                if (g != gen) return@launch
                req = r
                plan = p
                planStart = first
                budgetText = r.budget?.toString() ?: ""
                // A saved plan stays saved: re-planning updates it.
                if (savedId != null) onKeep(saved(r, p, first))
                Haptics.success()
            } catch (e: AiException) {
                if (g == gen) error = e.message
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (g == gen) error = "Couldn’t reach the assistant"
            } finally {
                if (g == gen) busy = false
            }
        }
    }

    fun make() {
        val s = start
        when {
            to.isBlank() -> error = "Where are you going?"
            s == null || days.isEmpty() -> error = "Pick your dates"
            left != null && left <= 0 -> error = "Travel and hotel use up the whole budget"
            else -> run(
                TripRequest(
                    to = to.trim(),
                    from = from.trim().ifEmpty { null },
                    dates = days.map { fmt("EEE d MMM", it) },
                    people = people,
                    budget = budget,
                    travel = travel,
                    hotel = hotel,
                    style = vibes.joinToString(", ").ifEmpty { null },
                ),
                s,
            )
        }
    }

    Sheet(
        open = open,
        onClose = onClose,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                SheetTitle(
                    when {
                        plan != null -> "Your "
                        savedId != null -> "Edit "
                        else -> "Plan a "
                    },
                    "trip",
                )
                if (plan != null) {
                    Row(
                        Modifier.tapArea {
                            Haptics.tap()
                            plan = null
                            error = null
                        },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Lucide.Pencil, c.accentInk, size = 15.dp)
                        T("Edit trip", sans(13f, W.Bold), color = c.accentInk)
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
            label = "trip",
        ) { p ->
            val r = req
            if (p != null && r != null) {
                Column(Modifier.padding(top = 8.dp, bottom = 12.dp)) {
                    if (savedId != null) {
                        Field(
                            name,
                            { v ->
                                name = v
                                if (v.isNotBlank()) onKeep(saved(r, p, planStart).copy(name = v.trim()))
                            },
                            "Plan name",
                            Modifier.padding(bottom = 12.dp),
                            textStyle = sans(16f, W.Bold),
                            leading = { Icon(Lucide.Pencil, c.ink3, size = 16.dp) },
                            maxLength = 40,
                        )
                    }
                    TripView(
                        plan = p,
                        req = r,
                        busy = busy,
                        error = error,
                        onReplan = { amount -> run(r.copy(budget = amount), planStart) },
                        onSave = onSave,
                        open = { openUrl(context, it) },
                    )
                    val r16 = RoundedCornerShape(16.dp)
                    if (savedId == null) {
                        Btn(
                            Modifier
                                .padding(top = 16.dp)
                                .fillMaxWidth()
                                .press(enabled = !busy) { keep(r, p) }
                                .gel(r16)
                                .height(52.dp),
                        ) {
                            Icon(Lucide.FolderPlus, Color.White, size = 18.dp)
                            T("Save plan", sans(15f, W.Bold), color = Color.White)
                        }
                    }
                    Row(Modifier.padding(top = if (savedId == null) 8.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn(Modifier.weight(1f).press { shareTrip(context, p, r) }.inkFill(r16)) {
                            Icon(Lucide.Share2, c.paper, size = 16.dp)
                            T("Share", sans(14f, W.Bold), color = c.paper)
                        }
                        Btn(Modifier.weight(1f).press(enabled = !busy) { run(r, planStart) }.background(c.accent.copy(alpha = 0.10f), r16)) {
                            if (busy) Spinner(c.accentInk, size = 16.dp) else Icon(Lucide.Sparkles, c.accentInk, size = 16.dp)
                            T("Another plan", sans(14f, W.Bold), color = c.accentInk)
                        }
                    }
                    if (savedId != null) {
                        Row(
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(top = 14.dp)
                                .tapArea {
                                    Haptics.tap()
                                    onDelete(saved(r, p, planStart))
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Lucide.Trash2, c.red600, size = 14.dp)
                            T("Delete plan", sans(13f, W.Bold), color = c.red600)
                        }
                    }
                    T(
                        if (savedId != null) "Saved · re-planning updates this plan · prices and timings are estimates"
                        else "AI plan · prices and timings are estimates, check before you go",
                        sans(11.5f).copy(textAlign = TextAlign.Center),
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = c.ink3,
                    )
                }
            } else {
                Column(Modifier.padding(top = 8.dp, bottom = 12.dp)) {
                    // where
                    Label("Where")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field(
                            from, { from = it; error = null }, "From — e.g. Bengaluru",
                            leading = { Icon(Lucide.LocateFixed, c.ink3, size = 18.dp) },
                            maxLength = 60,
                        )
                        Field(
                            to, { to = it; error = null }, "To — e.g. Mysuru",
                            leading = { Icon(Lucide.MapPin, c.accent, size = 18.dp) },
                            maxLength = 60,
                        )
                    }

                    // when
                    Label("When", Modifier.padding(top = 20.dp))
                    RangeCalendar(start, end, now) { d ->
                        Haptics.tap()
                        hint = null
                        val s = start
                        when {
                            s == null || end != null && end != s -> { start = d; end = null }
                            d < s -> { start = d; end = null }
                            dayDiff(s, d) >= MAX_DAYS -> {
                                end = addDays(s, MAX_DAYS - 1)
                                hint = "Trips can be up to $MAX_DAYS days"
                            }
                            else -> end = d
                        }
                    }
                    T(
                        hint ?: when {
                            days.isEmpty() -> "Tap a start date"
                            days.size == 1 -> "${fmt("EEE d MMM", days[0])} · day trip${if (end == null) " — tap another date for more days" else ""}"
                            else -> "${fmt("EEE d", days.first())} – ${fmt("EEE d MMM", days.last())} · ${days.size} days, ${days.size - 1} night${if (days.size > 2) "s" else ""}"
                        },
                        sans(13f, W.Semibold),
                        Modifier.padding(top = 8.dp, start = 4.dp),
                        color = if (hint != null) c.amberChipText else c.ink2,
                    )

                    // who + how much
                    Label("Travellers", Modifier.padding(top = 20.dp))
                    Row(
                        Modifier.fillMaxWidth().card(RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Lucide.Users, c.ink2, size = 20.dp)
                        T(if (people == 1) "Just me" else "$people people", sans(15f, W.Bold), Modifier.weight(1f))
                        Stepper(people, 1, MAX_PEOPLE) { people = it }
                    }

                    Label("Budget · optional", Modifier.padding(top = 20.dp))
                    Field(
                        budgetText,
                        { v -> budgetText = v.filter { it.isDigit() }.trimStart('0'); error = null },
                        "Total for everyone",
                        leading = { T("₹", sans(17f, W.Bold), color = c.ink2) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        maxLength = 8,
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((label, value, set) in listOf(
                            Triple("Travel", travelText) { v: String -> travelText = v },
                            Triple("Hotel", hotelText) { v: String -> hotelText = v },
                        )) {
                            Field(
                                value,
                                { v -> set(v.filter { it.isDigit() }.trimStart('0')); error = null },
                                "$label ₹",
                                Modifier.weight(1f),
                                leading = { Icon(if (label == "Hotel") Lucide.Bed else Lucide.TrainFront, c.ink3, size = 18.dp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                maxLength = 7,
                            )
                        }
                    }
                    T(
                        when {
                            left != null && left <= 0 -> "Travel and hotel use up the whole budget"
                            budget != null && left != null && left != budget -> "${rupees(left)} left for food, cafés and places after travel & hotel — about ${rupees(left / people / days.size.coerceAtLeast(1))} per person a day"
                            budget != null -> "${rupees(budget)} for $people → about ${rupees(budget / people)} per person. Add travel and hotel costs above and we’ll plan with what’s left"
                            else -> "Leave the budget empty and we’ll estimate one — you can raise or lower it after. Travel & hotel aren’t planned, just added in"
                        },
                        sans(12.5f),
                        Modifier.padding(top = 6.dp, start = 4.dp),
                        color = if (left != null && left <= 0) c.red600 else c.ink3,
                    )

                    Label("Into · optional", Modifier.padding(top = 20.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (v in VIBES) {
                            val on = v in vibes
                            val shape = CircleShape
                            T(
                                v,
                                sans(13f, W.Semibold),
                                Modifier
                                    .tapArea {
                                        Haptics.tap()
                                        vibes = if (on) vibes - v else vibes + v
                                    }
                                    .let { if (on) it.inkFill(shape) else it.background(c.surface, shape) }
                                    .border(1.5.dp, if (on) c.ink else c.line, shape)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                color = if (on) c.paper else c.ink2,
                            )
                        }
                    }

                    error?.let {
                        T(it, sans(13f).copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(top = 20.dp), color = c.red600)
                    }

                    val ready = to.isNotBlank() && days.isNotEmpty()
                    Btn(
                        Modifier
                            .padding(top = 20.dp)
                            .fillMaxWidth()
                            .graphicsLayer { alpha = if (ready && !busy) 1f else 0.5f }
                            .press(enabled = !busy) { make() }
                            .gel(RoundedCornerShape(16.dp))
                            .height(56.dp),
                    ) {
                        if (busy) Spinner(Color.White, size = 20.dp) else Icon(Lucide.Sparkles, Color.White, size = 20.dp)
                        T(
                            when {
                                busy -> "Planning your trip…"
                                savedId != null -> "Re-plan “${name.ifBlank { "${to.trim()} plan" }}”"
                                to.isBlank() -> "Plan my trip"
                                else -> "Plan ${days.size.takeIf { it > 1 }?.let { "$it days in " } ?: "my day in "}${to.trim()}"
                            },
                            sans(16f, W.Bold),
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                    T(
                        "Takes about 20 seconds · places, meals, stays and costs, day by day",
                        sans(11.5f).copy(textAlign = TextAlign.Center),
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = c.ink3,
                    )
                }
            }
        }
    }
}

private fun shareTrip(context: android.content.Context, p: TripPlan, r: TripRequest) {
    Haptics.tap()
    val total = p.travel + p.hotel + p.buffer + p.spent
    val text = buildString {
        appendLine(p.title)
        if (p.summary.isNotEmpty()) appendLine(p.summary)
        appendLine("${r.from?.let { "$it → " } ?: ""}${r.to} · ${p.people} ${if (p.people == 1) "person" else "people"} · ${rupees(total)}${p.budget?.let { " of ${rupees(it)}" } ?: ""}")
        if (p.travel > 0 || p.hotel > 0) appendLine("Travel ${rupees(p.travel)} · Hotel ${rupees(p.hotel)} · Plan ${rupees(p.spent)}${if (p.buffer > 0) " · Buffer ${rupees(p.buffer)}" else ""}")
        p.days.forEachIndexed { n, d ->
            appendLine()
            appendLine("Day ${n + 1} · ${d.date}${if (d.theme.isNotEmpty()) " — ${d.theme}" else ""}")
            for (s in d.stops) appendLine("${s.time}  ${s.name}${if (s.cost > 0) " (${rupees(s.cost)})" else ""}${if (s.address.isNotEmpty()) "\n        ${s.address}" else ""}")
        }
        appendLine()
        append("Planned with Wanderlist")
    }
    shareText(context, p.title, text)
}

@Composable
private fun Btn(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.height(48.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun RoundIcon(icon: com.devrihan.wanderlist.ui.icons.LucideIcon, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Wl.c
    Box(
        Modifier
            .size(36.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .background(c.paper2, CircleShape)
            .tapArea(enabled = enabled) {
                Haptics.tap()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, c.ink, size = 18.dp) }
}

@Composable
private fun Stepper(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RoundIcon(Lucide.Minus, value > min) { onChange(value - 1) }
        T("$value", sans(16f, W.Extrabold).copy(textAlign = TextAlign.Center), Modifier.width(24.dp))
        RoundIcon(Lucide.Plus, value < max) { onChange(value + 1) }
    }
}

/** A month grid for picking a date range; past days are off. */
@Composable
private fun RangeCalendar(start: Long?, end: Long?, now: Long, onPick: (Long) -> Unit) {
    val c = Wl.c
    val today = remember(now) { startOfDay(now) }
    val thisMonth = remember(today) { cal(today).apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis }
    var month by remember { mutableLongStateOf(start?.let { s -> cal(s).apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis } ?: thisMonth) }
    val last = end ?: start

    Column(Modifier.fillMaxWidth().card(RoundedCornerShape(20.dp)).padding(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val canBack = month > thisMonth
            RoundIcon(Lucide.ChevronLeft, canBack) { month = cal(month).apply { add(Calendar.MONTH, -1) }.timeInMillis }
            T(fmt("MMMM yyyy", month), sans(15f, W.Bold).copy(textAlign = TextAlign.Center), Modifier.weight(1f))
            RoundIcon(Lucide.ChevronRight) { month = cal(month).apply { add(Calendar.MONTH, 1) }.timeInMillis }
        }
        Row(Modifier.fillMaxWidth()) {
            for (d in listOf("S", "M", "T", "W", "T", "F", "S")) {
                T(d, sans(11.5f, W.Bold).copy(textAlign = TextAlign.Center), Modifier.weight(1f).padding(vertical = 4.dp), color = c.ink3)
            }
        }
        val lead = weekdayOf(month)
        val count = cal(month).getActualMaximum(Calendar.DAY_OF_MONTH)
        val rows = (lead + count + 6) / 7
        for (row in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val n = row * 7 + col - lead + 1
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (n in 1..count) {
                            val d = startOfDay(cal(month).apply { set(Calendar.DAY_OF_MONTH, n) }.timeInMillis)
                            val past = d < today
                            val edge = d == start || d == last
                            val inside = start != null && last != null && d > start && d < last
                            // the band joining the two ends of the range
                            if (start != null && last != null && last != start && (inside || edge)) {
                                Row(Modifier.fillMaxWidth().fillMaxHeight().padding(vertical = 4.dp)) {
                                    val band = c.accent.copy(alpha = 0.12f)
                                    Box(Modifier.weight(1f).fillMaxHeight().background(if (d != start) band else Color.Transparent))
                                    Box(Modifier.weight(1f).fillMaxHeight().background(if (d != last) band else Color.Transparent))
                                }
                            }
                            val dot = Modifier.padding(4.dp).fillMaxWidth().aspectRatio(1f)
                            Box(
                                dot
                                    .let { if (edge) it.inkFill(CircleShape) else it }
                                    .let { if (d == today && !edge) it.border(1.5.dp, c.line, CircleShape) else it }
                                    .tapArea(enabled = !past) { onPick(d) },
                                contentAlignment = Alignment.Center,
                            ) {
                                T(
                                    "$n",
                                    sans(14f, if (edge) W.Bold else W.Semibold),
                                    color = when {
                                        edge -> c.paper
                                        past -> c.ink3.copy(alpha = 0.45f)
                                        inside -> c.accentInk
                                        else -> c.ink
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The finished plan: header, budget, then each day as a timeline. */
@Composable
fun TripView(
    plan: TripPlan,
    req: TripRequest,
    busy: Boolean,
    error: String?,
    onReplan: (Int) -> Unit,
    onSave: (ItemDraft) -> Unit,
    open: (String) -> Unit,
) {
    val c = Wl.c
    var saved by remember(plan) { mutableStateOf(emptySet<String>()) }
    Column {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(TRIP_GRADIENT)
                .padding(16.dp),
        ) {
            T(
                "${req.from?.let { "$it → " } ?: ""}${req.to}".uppercase(),
                sans(11.5f, W.Bold, tracking = 0.1f),
                Modifier.graphicsLayer { alpha = 0.85f },
                color = Color.White,
            )
            T(plan.title, serif(26f, lineHeight = 1.25f), Modifier.padding(top = 2.dp), color = Color.White)
            if (plan.summary.isNotEmpty()) {
                T(plan.summary, sans(13.5f), Modifier.padding(top = 4.dp).graphicsLayer { alpha = 0.9f }, color = Color.White)
            }
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val chips = listOfNotNull(
                    "${plan.days.size} day${if (plan.days.size > 1) "s" else ""}",
                    if (plan.people == 1) "Solo" else "${plan.people} people",
                    plan.km.takeIf { it > 0 }?.let { "~$it km" },
                )
                for (t in chips) {
                    T(t, sans(12f, W.Bold), Modifier.background(Color.White.copy(alpha = 0.22f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), color = Color.White)
                }
            }
        }

        BudgetCard(plan, busy, error, onReplan)

        plan.days.forEachIndexed { n, day ->
            key(n) { DaySection(n, day, req, saved, onSave = { s, d -> saved = saved + s; onSave(d) }, open = open) }
        }

        if (plan.tips.isNotEmpty()) {
            Column(Modifier.padding(top = 4.dp).padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
private fun BudgetCard(plan: TripPlan, busy: Boolean, error: String?, onReplan: (Int) -> Unit) {
    val c = Wl.c
    val fixed = plan.travel + plan.hotel
    val total = fixed + plan.buffer + plan.spent
    val base = plan.budget ?: plan.estimate ?: total
    var target by remember(plan) { mutableIntStateOf(base) }
    val step = if (target < 10_000) 500 else if (target < 50_000) 1_000 else 5_000

    Column(Modifier.padding(top = 12.dp).fillMaxWidth().card(RoundedCornerShape(20.dp)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Lucide.Wallet, c.ink2, size = 16.dp)
            T(if (plan.budget != null) "YOUR BUDGET" else "ESTIMATED COST", sans(12f, W.Bold, tracking = 0.08f), color = c.ink3)
        }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            T(rupees(total), sans(28f, W.Extrabold, lineHeight = 1.2f, tracking = TIGHT))
            if (plan.budget != null) T("of ${rupees(plan.budget)}", sans(14f, W.Semibold), Modifier.padding(bottom = 4.dp), color = c.ink3)
        }
        T(
            "${rupees(total / plan.people.coerceAtLeast(1))} per person${if (plan.people > 1) " · for ${plan.people} people" else ""}",
            sans(13f),
            color = c.ink2,
        )
        val over = plan.budget?.let { total - it }?.takeIf { it > 0 }
        if (over != null) {
            T(
                "That’s ${rupees(over)} over — try another plan or raise the budget.",
                sans(12.5f, W.Semibold),
                Modifier.padding(top = 8.dp).fillMaxWidth().background(c.amberChip, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                color = c.amberChipText,
            )
        }

        // where the money goes, line by line
        val rows = buildList {
            if (plan.travel > 0) add(Bucket("travel", "Travel there & back", Color(0xFF5B8DEF)) to plan.travel)
            if (plan.hotel > 0) add(Bucket("hotel", "Hotel", Color(0xFFB794FF)) to plan.hotel)
            for (b in BUCKETS) (plan.split[b.key] ?: 0).takeIf { it > 0 }?.let { add(b to it) }
            if (plan.buffer > 0) add(Bucket("buffer", "Emergency buffer", Color(0xFF9AA0A6)) to plan.buffer)
        }
        if (rows.isNotEmpty()) {
            Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(10.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((b, v) in rows) Box(Modifier.weight(v.toFloat()).fillMaxHeight().background(b.color))
            }
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((b, v) in rows) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(8.dp).background(b.color, CircleShape))
                        T(b.label, sans(13f, W.Semibold), Modifier.weight(1f), color = c.ink2)
                        T(
                            when (b.key) {
                                "travel", "hotel" -> "yours"
                                "buffer" -> "keep aside"
                                else -> "in the plan"
                            },
                            sans(11.5f),
                            color = c.ink3,
                        )
                        T(rupees(v), sans(13.5f, W.Bold).copy(textAlign = TextAlign.End), Modifier.width(72.dp))
                    }
                }
            }
            if (plan.planBudget != null) {
                T(
                    "The plan spends ${rupees(plan.spent)} of the ${rupees(plan.planBudget)} left after travel & hotel" +
                        if (plan.buffer > 0) " and buffer." else ".",
                    sans(12f),
                    Modifier.padding(top = 8.dp),
                    color = c.ink3,
                )
            }
            if (plan.buffer > 0) {
                T(
                    "The budget is tight, so ${rupees(plan.buffer)} is kept aside for emergencies — a late cab, a pharmacy run, a missed bus.",
                    sans(12f),
                    Modifier.padding(top = 4.dp),
                    color = c.ink3,
                )
            }
        }

        // raise or lower it
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(1.dp).background(c.line))
        T("Change the total budget", sans(12.5f, W.Semibold), Modifier.padding(top = 12.dp), color = c.ink3)
        Row(Modifier.padding(top = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundIcon(Lucide.Minus, target - step >= fixed + 500) { target -= step }
            T(rupees(target), sans(18f, W.Extrabold).copy(textAlign = TextAlign.Center), Modifier.weight(1f))
            RoundIcon(Lucide.Plus) { target += step }
        }
        if (target != base) {
            Btn(
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .press(enabled = !busy) { onReplan(target) }
                    .gel(RoundedCornerShape(14.dp)),
            ) {
                if (busy) Spinner(Color.White, size = 16.dp) else Icon(Lucide.RefreshCw, Color.White, size = 16.dp)
                T(if (busy) "Re-planning…" else "Re-plan for ${rupees(target)}", sans(14f, W.Bold), color = Color.White)
            }
        }
        error?.let { T(it, sans(12.5f).copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth().padding(top = 8.dp), color = c.red600) }
    }
}

@Composable
private fun DaySection(
    n: Int,
    day: TripDay,
    req: TripRequest,
    saved: Set<String>,
    onSave: (String, ItemDraft) -> Unit,
    open: (String) -> Unit,
) {
    val c = Wl.c
    val cost = day.stops.sumOf { it.cost }
    val km = day.stops.sumOf { it.km }
    Column(Modifier.padding(top = 20.dp)) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("DAY ${n + 1} · ${day.date.uppercase()}", sans(12f, W.Bold, tracking = 0.08f), color = c.accentInk)
                if (day.theme.isNotEmpty()) T(day.theme, sans(18f, W.Bold, tracking = TIGHT))
            }
            Column(horizontalAlignment = Alignment.End) {
                T(rupees(cost), sans(14f, W.Extrabold))
                if (km >= 1) T("${km.roundToInt()} km", sans(12f, W.Semibold), color = c.ink3)
            }
        }
        // whole-day route
        val points = day.stops.filter { it.kind != "local" }.map { placeQuery(it, req) }
        if (points.size >= 2) {
            Row(
                Modifier.padding(top = 6.dp, start = 4.dp).tapArea {
                    Haptics.tap()
                    val pts = points.take(10)
                    var q = "api=1&origin=${enc(pts.first())}&destination=${enc(pts.last())}"
                    if (pts.size > 2) q += "&waypoints=${enc(pts.subList(1, pts.size - 1).joinToString("|"))}"
                    open("https://www.google.com/maps/dir/?${q.replace("%7C", "|")}")
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Lucide.Map, c.accentInk, size = 14.dp)
                T("Day route in Maps", sans(12.5f, W.Bold), color = c.accentInk)
            }
        }

        Column(Modifier.padding(top = 12.dp)) {
            day.stops.forEachIndexed { i, s ->
                key(i) {
                    val id = "$n:$i"
                    StopRow(
                        s = s,
                        index = n * 20 + i,
                        last = i == day.stops.size - 1,
                        saved = id in saved,
                        onOpen = {
                            Haptics.tap()
                            open("https://www.google.com/maps/search/?api=1&query=${enc(placeQuery(s, req))}")
                        },
                        onSave = catOfKind(s.kind)?.let { cat ->
                            {
                                Haptics.success()
                                onSave(id, ItemDraft(title = s.name, category = cat, note = s.note.ifEmpty { null }, location = s.address.ifEmpty { req.to }))
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun StopRow(s: TripStop, index: Int, last: Boolean, saved: Boolean, onOpen: () -> Unit, onSave: (() -> Unit)?) {
    val c = Wl.c
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index % 20) * 40L)
        appear.animateTo(1f, framerSpring(300f, 30f))
    }
    val dy = with(LocalDensity.current) { 10.dp.toPx() }
    val lineColor = c.line
    val cat = catOfKind(s.kind)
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
                    drawRoundRect(lineColor, topLeft = Offset(21 * px, 48 * px), size = Size(2 * px, size.height - 52 * px), cornerRadius = CornerRadius(px, px))
                }
            }
            .padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(44.dp).background(if (cat != null) c.tint(cat) else c.paper2, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                cat != null -> CatArt(cat, 26.dp)
                s.kind == "stay" -> Icon(Lucide.Bed, c.ink2, size = 20.dp)
                s.kind == "travel" && (s.go ?: s.name).contains("train", ignoreCase = true) -> Icon(Lucide.TrainFront, c.ink2, size = 20.dp)
                else -> Icon(Lucide.Car, c.ink2, size = 20.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            val hop = listOfNotNull(s.km.takeIf { it > 0 }?.let { if (it < 10) "%.1f km".format(it) else "${it.roundToInt()} km" }, s.go?.takeIf { it.isNotEmpty() })
            if (hop.isNotEmpty()) T("↓ ${hop.joinToString(" · ")}", sans(11.5f, W.Semibold), Modifier.padding(bottom = 2.dp), color = c.ink3)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(s.time, sans(13f, W.Extrabold), color = c.accentInk)
                s.stay?.takeIf { it.isNotEmpty() }?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Lucide.Clock, c.ink3, size = 12.dp)
                        T(it, sans(11.5f, W.Semibold), color = c.ink3)
                    }
                }
            }
            T(s.name, sans(15.5f, W.Bold, lineHeight = 1.35f, tracking = TIGHT), Modifier.tapArea(onClick = onOpen))
            if (s.address.isNotEmpty()) {
                Row(
                    Modifier.padding(top = 1.dp).tapArea(onClick = onOpen),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Lucide.MapPin, if (s.lat != null) c.accent else c.ink3, size = 12.dp)
                    T1(s.address, sans(12f), color = c.ink3)
                }
            }
            if (s.note.isNotEmpty()) T(s.note, sans(13f), Modifier.padding(top = 2.dp), color = c.ink2)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T(
                if (s.cost > 0) rupees(s.cost) else "Free",
                sans(13f, W.Extrabold),
                Modifier
                    .background(if (s.cost > 0) c.paper2 else c.emerald50, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                color = if (s.cost > 0) c.ink else c.emerald700,
            )
            if (onSave != null) {
                Box(
                    Modifier
                        .size(30.dp)
                        .background(if (saved) c.accent.copy(alpha = 0.12f) else Color.Transparent, CircleShape)
                        .border(1.5.dp, if (saved) Color.Transparent else c.line, CircleShape)
                        .tapArea(enabled = !saved, onClick = onSave),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (saved) Lucide.Check else Lucide.Plus, if (saved) c.accent else c.ink3, size = 15.dp, strokeWidth = 2.4f) }
            }
        }
    }
}
