package com.devrihan.wanderlist.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.ui.Label
import com.devrihan.wanderlist.data.CategoryId
import com.devrihan.wanderlist.data.SavedTrip
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.data.Settings
import com.devrihan.wanderlist.data.WEEKDAYS_LONG
import com.devrihan.wanderlist.data.catOf
import com.devrihan.wanderlist.logic.addDays
import com.devrihan.wanderlist.logic.formatTime
import com.devrihan.wanderlist.logic.mapsUrl
import com.devrihan.wanderlist.logic.reminderDates
import com.devrihan.wanderlist.logic.weekdayOf
import com.devrihan.wanderlist.logic.weekendLabel
import com.devrihan.wanderlist.logic.weekendWarning
import com.devrihan.wanderlist.ui.Avatar
import com.devrihan.wanderlist.ui.Art
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.T1
import com.devrihan.wanderlist.ui.card
import com.devrihan.wanderlist.ui.cssLinear
import com.devrihan.wanderlist.ui.fade
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.gel
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.openUrl
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.theme.Serif
import com.devrihan.wanderlist.ui.theme.TIGHT
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import com.devrihan.wanderlist.ui.theme.serif
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HERO = cssLinear(135f, 0f to Color(0xFFFF4F8B), 0.45f to Color(0xFFFF8AB3), 1f to Color(0xFFB794FF))

private fun weekendRange(now: Long): String {
    val d = weekdayOf(now)
    val sat = addDays(now, if (d == 0) -1 else 6 - d)
    val sun = addDays(sat, 1)
    val f = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
    return "${f.format(Date(sat))} – ${f.format(Date(sun))}"
}

/** framer-motion `initial → animate` entrance: fade, slide up, scale, rotate. */
@Composable
private fun Modifier.appear(
    delayMs: Long = 0,
    dy: Dp = 0.dp,
    fromScale: Float = 1f,
    fromRotate: Float = 0f,
    dx: Dp = 0.dp,
    spec: AnimationSpec<Float> = framerSpring(300f, 30f),
): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) delay(delayMs)
        p.animateTo(1f, spec)
    }
    val density = LocalDensity.current
    val dyPx = with(density) { dy.toPx() }
    val dxPx = with(density) { dx.toPx() }
    return graphicsLayer {
        val v = p.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * dyPx
        translationX = (1f - v) * dxPx
        val s = fromScale + (1f - fromScale) * v
        scaleX = s
        scaleY = s
        rotationZ = (1f - v) * fromRotate
    }
}

/** `border-2 border-dashed border-line` */
private fun Modifier.dashed(color: Color, radius: Dp, width: Dp = 2.dp): Modifier = drawBehind {
    val w = width.toPx()
    val r = radius.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(w / 2, w / 2),
        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(r, r),
        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 3, w * 3))),
    )
}

@Composable
fun WeekendScreen(
    picks: List<Item>,
    pendingCount: Int,
    settings: Settings,
    now: Long,
    permission: String,
    onShuffle: () -> Unit,
    onSwap: (String) -> Boolean,
    onDone: (String) -> Unit,
    onOpen: (Item) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onEnableNotifications: () -> Unit,
    me: String,
    profiles: Map<String, Profile>,
    onPlan: (List<String>) -> Unit,
    state: ScrollState,
    trips: List<SavedTrip> = emptyList(),
    onTrip: (String?) -> Unit = {},
) {
    val c = Wl.c
    var spin by remember { mutableIntStateOf(0) }
    val next = remember(settings, now) { reminderDates(settings, 1, now).firstOrNull() }
    val label = weekendLabel(now)
    val notifOk = permission == "granted"

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(state)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 12.dp, bottom = 144.dp)
            .padding(horizontal = 20.dp),
    ) {
        Column(Modifier.padding(top = 12.dp).appear(dy = 12.dp)) {
            T("This", sans(40f, W.Extrabold, lineHeight = 1.02f, tracking = -0.035f))
            T("weekend", serif(50f, italic = true, lineHeight = 1.02f, tracking = -0.01f), color = c.accent)
        }
        T(weekendRange(now), sans(14f), Modifier.padding(top = 8.dp), color = c.ink2)

        // hero
        val heroShape = RoundedCornerShape(28.dp)
        Box(
            Modifier
                .padding(top = 20.dp)
                .appear(delayMs = 50, fromScale = 0.96f, spec = framerSpring(260f, 26f))
                .fillMaxWidth()
                .clip(heroShape)
                .background(HERO)
                .drawBehind {
                    val px = 1.dp.toPx()
                    drawCircle(Color.White.copy(alpha = 0.2f), radius = 88 * px, center = Offset(size.width - 48 * px, 32 * px))
                    val yellow = Color(0xFFFFD27A).copy(alpha = 0.4f)
                    val ctr = Offset(48 * px, size.height - 16 * px)
                    drawCircle(
                        Brush.radialGradient(0f to yellow, 0.6f to yellow, 1f to yellow.fade(), center = ctr, radius = 96 * px),
                        radius = 96 * px,
                        center = ctr,
                    )
                }
                .padding(20.dp),
        ) {
            Column {
                T(label.uppercase(), sans(12f, W.Bold, tracking = 0.12f), Modifier.graphicsLayer { alpha = 0.85f }, color = Color.White)
                val italic = SpanStyle(fontStyle = FontStyle.Italic, fontFamily = Serif)
                T(
                    buildAnnotatedString {
                        if (picks.isNotEmpty()) {
                            append(if (picks.size == 1) "One idea " else "${picks.size} ideas ")
                            pushStyle(italic); append("for you"); pop()
                        } else {
                            append("Nothing ")
                            pushStyle(italic); append("planned"); pop()
                            append(" yet")
                        }
                    },
                    serif(32f, lineHeight = 1.25f),
                    Modifier.padding(top = 4.dp),
                    color = Color.White,
                )
                val canShuffle = pendingCount >= 2
                val diceAngle by animateFloatAsState(spin * 360f, framerSpring(200f, 15f), label = "dice")
                val pill = CircleShape
                Row(
                    Modifier
                        .padding(top = 16.dp)
                        .graphicsLayer { alpha = if (canShuffle) 1f else 0.6f }
                        .press(enabled = canShuffle, scale = 0.95f) {
                            Haptics.thud()
                            spin++
                            onShuffle()
                        }
                        .dropShadow(pill, Shadow(15.dp, Color.Black.copy(alpha = 0.1f), spread = (-3).dp, offset = DpOffset(0.dp, 10.dp)))
                        .background(Color.White.copy(alpha = 0.95f), pill)
                        .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Lucide.Dices, c.accentInk, size = 18.dp, rotation = diceAngle)
                    T("Shuffle picks", sans(14f, W.Bold), color = c.accentInk)
                }
            }
        }

        // picks
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            picks.forEachIndexed { i, item ->
                key(item.id) {
                    PickCard(
                        item = item,
                        index = i,
                        canSwap = pendingCount > picks.size,
                        owner = if (item.owner != null && item.owner != me) profiles[item.owner] else null,
                        onSwap = { onSwap(item.id) },
                        onDone = { onDone(item.id) },
                        onOpen = { onOpen(item) },
                    )
                }
            }
        }

        if (picks.isNotEmpty()) {
            val shape = RoundedCornerShape(20.dp)
            Row(
                Modifier
                    .padding(top = 12.dp)
                    .appear(delayMs = 250, dy = 10.dp)
                    .press {
                        Haptics.tap()
                        onPlan(picks.map { it.id })
                    }
                    .gel(shape)
                    .fillMaxWidth()
                    .height(56.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Sparkles, Color.White, size = 18.dp, strokeWidth = 2.4f)
                T("Plan my day with ${if (picks.size == 1) "this" else "these"}", sans(15f, W.Bold), color = Color.White)
            }
        }

        if (pendingCount == 0) {
            Column(
                Modifier
                    .padding(top = 4.dp)
                    .appear()
                    .press(onClick = onAdd)
                    .fillMaxWidth()
                    .dashed(c.line, 24.dp)
                    .padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CatArt(Art.map, 44.dp)
                T("Add a few spots", sans(15f, W.Bold), Modifier.padding(top = 8.dp))
                T("We'll pick from them every week.", sans(13f), Modifier.padding(top = 2.dp), color = c.ink2)
            }
        }
        if (pendingCount in 1 until settings.picks) {
            T(
                "Add more to your list to get ${settings.picks} ideas each weekend.",
                sans(12.5f).copy(textAlign = TextAlign.Center),
                Modifier.fillMaxWidth().padding(top = 12.dp).padding(horizontal = 8.dp),
                color = c.ink3,
            )
        }

        // trip planner
        Row(
            Modifier
                .padding(top = 20.dp)
                .appear(delayMs = 150, dy = 10.dp)
                .press(scale = 0.98f) {
                    Haptics.tap()
                    onTrip(null)
                }
                .fillMaxWidth()
                .card(RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(44.dp).background(c.accent.copy(alpha = 0.12f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Lucide.Route, c.accent, size = 20.dp) }
            Column(Modifier.weight(1f)) {
                T(if (trips.isEmpty()) "Plan a trip" else "Plan a new trip", sans(15f, W.Bold))
                T("Pick a place, dates and budget — get a day-by-day plan", sans(13f), color = c.ink2)
            }
            Icon(Lucide.ChevronRight, c.ink3, size = 20.dp)
        }

        // saved trip plans
        if (trips.isNotEmpty()) {
            Label("Saved plans · ${trips.size}", Modifier.padding(top = 20.dp).appear(delayMs = 170, dy = 10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (t in trips) key(t.id) {
                    val by = t.owner?.takeIf { it != me }?.let { profiles[it] }
                    SavedTripRow(t, by?.let { p -> p.displayName?.substringBefore(' ') ?: p.username ?: "a buddy" }) { onTrip(t.id) }
                }
            }
        }

        // reminder
        val on = settings.enabled && notifOk
        Row(
            Modifier
                .padding(top = 20.dp)
                .appear(delayMs = 200, dy = 10.dp)
                .press(scale = 0.98f) {
                    Haptics.tap()
                    if (!notifOk && settings.enabled) onEnableNotifications() else onSettings()
                }
                .fillMaxWidth()
                .card(RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(44.dp).background(if (on) c.accent.copy(alpha = 0.12f) else c.paper2, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (on) Lucide.Bell else Lucide.BellOff, if (on) c.accent else c.ink3, size = 20.dp)
            }
            Column(Modifier.weight(1f)) {
                when {
                    !settings.enabled -> {
                        T("Weekly nudge is off", sans(15f, W.Bold))
                        T("Turn it on in settings", sans(13f), color = c.ink2)
                    }
                    !notifOk -> {
                        T("Enable notifications", sans(15f, W.Bold))
                        T("So we can nudge you every ${WEEKDAYS_LONG[settings.weekday]}", sans(13f), color = c.ink2)
                    }
                    else -> {
                        T("Next nudge", sans(15f, W.Bold))
                        val date = next?.let { SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(Date(it)) } ?: ""
                        T("$date · ${formatTime(settings.hour, settings.minute)}", sans(13f), color = c.ink2)
                    }
                }
            }
            Icon(Lucide.ChevronRight, c.ink3, size = 20.dp)
        }
    }
}

@Composable
private fun PickCard(
    item: Item,
    index: Int,
    canSwap: Boolean,
    owner: Profile?,
    onSwap: () -> Unit,
    onDone: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = Wl.c
    val cat = catOf(item.category)
    val context = LocalContext.current
    var swapSpin by remember { mutableIntStateOf(0) }
    val swapAngle by animateFloatAsState(swapSpin * 180f, framerSpring(300f, 20f), label = "swap")
    val warn = weekendWarning(item)
    val price = if (item.info?.free == true) "Free" else item.info?.price
    val hours = item.info?.hours

    Column(
        Modifier
            .appear(
                delayMs = 80L + index * 70L,
                dy = 24.dp,
                fromScale = 0.95f,
                fromRotate = if (index % 2 == 1) 2f else -2f,
                spec = framerSpring(320f, 28f),
            )
            .fillMaxWidth()
            .card(RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(56.dp).background(c.tint(item.category), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                CatArt(item.category, 36.dp)
            }
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    T("0${index + 1}", serif(15f, italic = true), color = c.ink3)
                    T(cat.label.uppercase(), sans(11f, W.Bold, tracking = 0.08f), color = c.catInk(item.category))
                }
                T(item.title, sans(18f, W.Bold, lineHeight = 1.375f, tracking = TIGHT), Modifier.padding(top = 2.dp))
                if (!item.location.isNullOrEmpty()) T1(item.location, sans(13f), Modifier.padding(top = 2.dp), color = c.ink2)
                if (owner != null) {
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Avatar(owner, 18.dp)
                        T("Added by @${owner.username}", sans(12f, W.Semibold), color = c.ink2)
                    }
                }
                if (!item.note.isNullOrEmpty()) {
                    T(
                        "“${item.note}”",
                        sans(13f).copy(fontStyle = FontStyle.Italic),
                        Modifier.padding(top = 6.dp),
                        color = c.ink2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (price != null || hours != null || warn != null) {
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (warn != null) Chip(Lucide.AlertTriangle, warn, c.amberChip, c.amberChipText, W.Bold)
                if (price != null) Chip(Lucide.Wallet, price, c.paper2, c.ink2, W.Semibold)
                if (hours != null) Chip(Lucide.Clock, hours, c.paper2, c.ink2, W.Semibold)
            }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val r12 = RoundedCornerShape(12.dp)
            ActionButton(Modifier.weight(1f).press(scale = 0.96f) {
                Haptics.tap()
                openUrl(context, mapsUrl(item))
            }.inkFill(r12)) {
                Icon(Lucide.Navigation, c.paper, size = 14.dp, strokeWidth = 2.6f)
                T("Go", sans(13f, W.Bold), color = c.paper)
            }
            ActionButton(Modifier.weight(1f).press(scale = 0.96f) {
                Haptics.tap()
                onOpen()
            }.background(c.accent.copy(alpha = 0.10f), r12)) {
                Icon(Lucide.Sparkles, c.accentInk, size = 14.dp, strokeWidth = 2.6f)
                T("Details", sans(13f, W.Bold), color = c.accentInk)
            }
            if (canSwap) {
                Box(
                    Modifier
                        .press(scale = 0.92f) {
                            Haptics.tap()
                            swapSpin++
                            onSwap()
                        }
                        .size(40.dp)
                        .background(c.paper2, r12),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Lucide.RefreshCw, c.ink2, size = 16.dp, strokeWidth = 2.4f, rotation = swapAngle)
                }
            }
            ActionButton(
                Modifier
                    .press(scale = 0.92f) {
                        Haptics.success()
                        onDone()
                    }
                    .background(c.emerald50, r12)
                    .padding(horizontal = 14.dp),
            ) {
                Icon(Lucide.Check, c.emerald700, size = 16.dp, strokeWidth = 2.8f)
                T("Been", sans(13f, W.Bold), color = c.emerald700)
            }
        }
    }
}

@Composable
private fun ActionButton(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun Chip(
    icon: com.devrihan.wanderlist.ui.icons.LucideIcon,
    text: String,
    bg: Color,
    fg: Color,
    weight: androidx.compose.ui.text.font.FontWeight,
) {
    Row(
        Modifier
            .background(bg, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, fg, size = 14.dp)
        T1(text, sans(12f, weight), color = fg)
    }
}

@Composable
private fun SavedTripRow(t: SavedTrip, by: String?, onOpen: () -> Unit) {
    val c = Wl.c
    val p = t.plan
    val total = p.travel + p.hotel + p.buffer + p.spent
    val days = t.req.dates.size
    val dates = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(t.start)) +
        if (days > 1) " – " + SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(t.start + (days - 1) * 86_400_000L)) else ""
    Row(
        Modifier
            .press(scale = 0.98f) {
                Haptics.tap()
                onOpen()
            }
            .fillMaxWidth()
            .card(RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(44.dp).background(c.tint(CategoryId.place), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) { CatArt(Art.map, 28.dp) }
        Column(Modifier.weight(1f)) {
            T(t.name, sans(15f, W.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            T(
                listOfNotNull(
                    by?.let { "by $it" },
                    "${t.req.from?.let { "$it → " } ?: ""}${t.req.to}",
                    dates,
                    if (t.req.people == 1) "solo" else "${t.req.people} people",
                ).joinToString(" · "),
                sans(12.5f),
                color = c.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            T("₹" + java.text.NumberFormat.getIntegerInstance(Locale("en", "IN")).format(total), sans(14f, W.Extrabold))
            T("$days day${if (days > 1) "s" else ""}", sans(11.5f, W.Semibold), color = c.ink3)
        }
    }
}
