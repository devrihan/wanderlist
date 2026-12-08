package com.devrihan.wanderlist.ui.sheets

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.Settings
import com.devrihan.wanderlist.data.WEEKDAYS
import com.devrihan.wanderlist.data.WEEKDAYS_LONG
import com.devrihan.wanderlist.logic.formatTime
import com.devrihan.wanderlist.logic.joinNames
import com.devrihan.wanderlist.ui.Art
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.Label
import com.devrihan.wanderlist.ui.PrivacyControls
import com.devrihan.wanderlist.ui.Sheet
import com.devrihan.wanderlist.ui.SheetTitle
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.ThemePref
import com.devrihan.wanderlist.ui.WlSwitch
import com.devrihan.wanderlist.ui.card
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.gel
import com.devrihan.wanderlist.ui.glass
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.LucideIcon
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.tapArea
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import com.devrihan.wanderlist.ui.theme.serif
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class ThemeOption(val id: ThemePref, val label: String, val icon: LucideIcon)

private val THEMES = listOf(
    ThemeOption(ThemePref.light, "Light", Lucide.Sun),
    ThemeOption(ThemePref.dark, "Dark", Lucide.Moon),
    ThemeOption(ThemePref.system, "System", Lucide.Smartphone),
)

@Composable
fun SettingsSheet(
    open: Boolean,
    onClose: () -> Unit,
    settings: Settings,
    onChange: (Settings) -> Unit,
    picks: List<Item>,
    permission: String,
    onTest: suspend () -> Boolean,
    onRequestPermission: () -> Unit,
    totalCount: Int,
    doneCount: Int,
    hasBuddies: Boolean,
    privacy: PrivacyControls?,
    theme: ThemePref,
    onTheme: (ThemePref) -> Unit,
) {
    val c = Wl.c
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sent by remember { mutableStateOf("idle") }
    var sentJob by remember { mutableStateOf<Job?>(null) }

    fun set(next: Settings) {
        Haptics.tap()
        onChange(next)
    }

    Sheet(open = open, onClose = onClose, title = { SheetTitle("Your ", "settings") }) {
        Column(Modifier.padding(top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // appearance
            Column {
                Label("Appearance")
                Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(6.dp)) {
                    Segments(
                        count = THEMES.size,
                        selected = THEMES.indexOfFirst { it.id == theme },
                        height = 56.dp,
                        pill = { m -> Box(m.card(RoundedCornerShape(15.dp))) },
                        onSelect = { i ->
                            Haptics.tap()
                            onTheme(THEMES[i].id)
                        },
                        pressScale = 1f,
                    ) { i, active ->
                        val col by animateColorAsState(if (active) c.ink else c.ink3, tween(150), label = "theme")
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(THEMES[i].icon, col, size = 18.dp)
                            T(THEMES[i].label, sans(12.5f, W.Bold), color = col)
                        }
                    }
                }
            }

            Label("Weekend nudge")
            // toggle
            Row(
                Modifier.fillMaxWidth().card(RoundedCornerShape(22.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconTile(Lucide.BellRing, c.accent, c.accent.copy(alpha = 0.12f))
                Column(Modifier.weight(1f)) {
                    T("Weekly reminder", sans(15f, W.Bold))
                    T(
                        if (settings.enabled) "Every ${WEEKDAYS_LONG[settings.weekday]} at ${formatTime(settings.hour, settings.minute)}" else "Off",
                        sans(13f),
                        color = c.ink2,
                    )
                }
                WlSwitch(settings.enabled, { set(settings.copy(enabled = it)) })
            }

            if (permission == "denied" && settings.enabled) {
                T(
                    "Notifications are blocked. Allow them for Wanderlist in your phone's Settings → Apps → Notifications.",
                    sans(13f),
                    Modifier.fillMaxWidth().background(c.amber50, RoundedCornerShape(16.dp)).padding(14.dp),
                    color = c.amber800,
                )
            }
            if (permission == "prompt" && settings.enabled) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .gel(RoundedCornerShape(16.dp))
                        .tapArea(onClick = onRequestPermission)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { T("Allow notifications", sans(14f, W.Bold), color = Color.White) }
            }

            val blockAlpha by animateFloatAsState(if (settings.enabled) 1f else 0.4f, tween(300), label = "block")
            Box {
                Column(Modifier.alpha(blockAlpha), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // day
                    Column {
                        Label("Day")
                        Segments(
                            count = 7,
                            selected = settings.weekday,
                            gap = 6.dp,
                            square = true,
                            pill = { m -> Box(m.gel(RoundedCornerShape(16.dp))) },
                            onSelect = { i -> set(settings.copy(weekday = i)) },
                            pressScale = 0.88f,
                            stiffness = 500f,
                            damping = 34f,
                            itemBackground = { active, m -> if (active) m else m.card(RoundedCornerShape(16.dp)) },
                        ) { i, active ->
                            T(WEEKDAYS[i].take(2), sans(13f, W.Bold), color = if (active) Color.White else c.ink2)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Label("Time")
                            val shape = RoundedCornerShape(16.dp)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .background(c.surface, shape)
                                    .border(1.5.dp, c.line, shape)
                                    .tapArea {
                                        TimePickerDialog(
                                            context,
                                            { _, h, m -> onChange(settings.copy(hour = h, minute = m)) },
                                            settings.hour,
                                            settings.minute,
                                            DateFormat.is24HourFormat(context),
                                        ).show()
                                    }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                T("%02d:%02d".format(settings.hour, settings.minute), sans(16f, W.Bold))
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Label("Ideas per nudge")
                            Box(Modifier.fillMaxWidth().height(52.dp).background(c.paper2, RoundedCornerShape(16.dp)).padding(4.dp)) {
                                Segments(
                                    count = 3,
                                    selected = settings.picks - 1,
                                    height = 44.dp,
                                    pill = { m -> Box(m.card(RoundedCornerShape(12.dp))) },
                                    onSelect = { i -> set(settings.copy(picks = i + 1)) },
                                    pressScale = 1f,
                                ) { i, active ->
                                    T("${i + 1}", sans(15f, W.Bold), color = if (active) c.ink else c.ink3)
                                }
                            }
                        }
                    }

                    if (hasBuddies) {
                        Row(
                            Modifier.fillMaxWidth().card(RoundedCornerShape(22.dp)).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(Modifier.size(44.dp).background(c.paper2, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                                CatArt(Art.map, 26.dp)
                            }
                            Column(Modifier.weight(1f)) {
                                T("Include buddies' spots", sans(15f, W.Bold))
                                T("Mix their ideas into your weekend picks", sans(13f), color = c.ink2)
                            }
                            WlSwitch(settings.includeBuddies, { set(settings.copy(includeBuddies = it)) })
                        }
                    }

                    // preview
                    Column {
                        Label("Preview")
                        Box(Modifier.fillMaxWidth().background(c.ink.copy(alpha = 0.04f), RoundedCornerShape(20.dp)).padding(12.dp)) {
                            Column(Modifier.fillMaxWidth().card(RoundedCornerShape(16.dp)).padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.size(16.dp).background(c.accent, CircleShape), contentAlignment = Alignment.Center) {
                                        T("●", sans(9f, lineHeight = 1f), color = Color.White)
                                    }
                                    T("Wanderlist · ${WEEKDAYS[settings.weekday]} ${formatTime(settings.hour, settings.minute)}", sans(11.5f), color = c.ink3)
                                }
                                T("Weekend is coming", sans(14f, W.Bold), Modifier.padding(top = 6.dp))
                                T(
                                    if (picks.isNotEmpty()) "How about ${joinNames(picks.map { it.title })}?"
                                    else "Your list is empty — add a few spots for the weekend.",
                                    sans(13f, lineHeight = 1.375f),
                                    color = c.ink2,
                                )
                            }
                        }
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .press {
                                Haptics.tap()
                                sentJob?.cancel()
                                sentJob = scope.launch {
                                    val ok = onTest()
                                    sent = if (ok) "sent" else "fail"
                                    delay(3000)
                                    sent = "idle"
                                }
                            }
                            .height(48.dp)
                            .inkFill(RoundedCornerShape(16.dp)),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Lucide.Send, c.paper, size = 16.dp)
                        T(
                            when (sent) {
                                "sent" -> "Arriving in 3 seconds…"
                                "fail" -> "Allow notifications first"
                                else -> "Send a test notification"
                            },
                            sans(14f, W.Bold),
                            color = c.paper,
                        )
                    }
                }
                if (!settings.enabled) {
                    // pointer-events-none while the reminder is off
                    Box(
                        Modifier
                            .matchParentSize()
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            },
                    )
                }
            }

            if (privacy != null) {
                Column(Modifier.padding(top = 8.dp).fillMaxWidth().card(RoundedCornerShape(22.dp)).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        IconTile(Lucide.EyeOff, c.ink2, c.ink.copy(alpha = 0.06f))
                        Column(Modifier.weight(1f)) {
                            T("Private mode", sans(15f, W.Bold))
                            T(if (privacy.hasPin) "PIN set" else "Set a PIN to start", sans(13f), color = c.ink2)
                        }
                    }
                    T(
                        buildAnnotatedString {
                            append("Hold the ")
                            withStyle(SpanStyle(fontWeight = W.Bold, color = c.ink)) { append("Where to next?") }
                            append(" heading for 1 second to hide your list, buddies and profile. To bring them back, hold it for 2 seconds and enter your PIN.")
                        },
                        sans(13f, lineHeight = 1.375f),
                        Modifier.padding(top = 12.dp),
                        color = c.ink2,
                    )
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(40.dp)
                                .inkFill(RoundedCornerShape(12.dp))
                                .tapArea {
                                    Haptics.tap()
                                    privacy.onSetPin()
                                },
                            contentAlignment = Alignment.Center,
                        ) { T(if (privacy.hasPin) "Change PIN" else "Set a PIN", sans(13.5f, W.Bold), color = c.paper) }
                        if (privacy.hasPin) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .background(c.paper2, RoundedCornerShape(12.dp))
                                    .tapArea {
                                        Haptics.tap()
                                        privacy.onRemovePin()
                                    },
                                contentAlignment = Alignment.Center,
                            ) { T("Remove PIN", sans(13.5f, W.Bold), color = c.ink2) }
                        }
                    }
                }
            }

            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Stat(totalCount - doneCount, "To explore", Modifier.weight(1f))
                Stat(doneCount, "Been there", Modifier.weight(1f))
            }
            T(
                "Wanderlist · picks change every week",
                sans(12f).copy(textAlign = TextAlign.Center),
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                color = c.ink3,
            )
        }
    }
}

@Composable
private fun IconTile(icon: LucideIcon, tint: Color, bg: Color) {
    Box(Modifier.size(44.dp).background(bg, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, tint, size = 20.dp)
    }
}

@Composable
private fun Stat(value: Int, label: String, modifier: Modifier = Modifier) {
    val c = Wl.c
    Column(modifier.card(RoundedCornerShape(20.dp)).padding(16.dp)) {
        T("$value", serif(34f, lineHeight = 1f))
        T(label, sans(12f, W.Semibold), Modifier.padding(top = 4.dp), color = c.ink3)
    }
}

/**
 * Equal-width options with a pill that slides to the selected one (framer's layoutId).
 * [square] makes each option as tall as it is wide.
 */
@Composable
private fun Segments(
    count: Int,
    selected: Int,
    modifier: Modifier = Modifier,
    gap: Dp = 0.dp,
    height: Dp = 48.dp,
    square: Boolean = false,
    pill: @Composable (Modifier) -> Unit,
    onSelect: (Int) -> Unit,
    pressScale: Float = 1f,
    stiffness: Float = 500f,
    damping: Float = 36f,
    itemBackground: @Composable (Boolean, Modifier) -> Modifier = { _, m -> m },
    item: @Composable (Int, Boolean) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val w = (maxWidth - gap * (count - 1)) / count
        val h = if (square) w else height
        val x by animateDpAsState((w + gap) * selected.coerceAtLeast(0), framerSpring(stiffness, damping), label = "seg")
        if (selected >= 0) pill(Modifier.offset(x = x).size(w, h))
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (i in 0 until count) {
                val active = i == selected
                Box(
                    itemBackground(
                        active,
                        Modifier
                            .size(w, h)
                            .then(if (pressScale < 1f) Modifier.press(scale = pressScale) { onSelect(i) } else Modifier.tapArea { onSelect(i) }),
                    ),
                    contentAlignment = Alignment.Center,
                ) { item(i, active) }
            }
        }
    }
}
