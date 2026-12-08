package com.devrihan.wanderlist.ui.sheets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawBehind
import com.devrihan.wanderlist.data.Ai
import com.devrihan.wanderlist.data.AiException
import com.devrihan.wanderlist.data.CATEGORIES
import com.devrihan.wanderlist.data.CategoryId
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.logic.hasLink
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Field
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.HRow
import com.devrihan.wanderlist.ui.ItemDraft
import com.devrihan.wanderlist.ui.Label
import com.devrihan.wanderlist.ui.SharedText
import com.devrihan.wanderlist.ui.Sheet
import com.devrihan.wanderlist.ui.SheetTitle
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.T1
import com.devrihan.wanderlist.ui.card
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.glass
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.Spinner
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.tapArea
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

private val SHAKE = floatArrayOf(0f, -10f, 10f, -6f, 6f, 0f)
private val WIGGLE = floatArrayOf(0f, -12f, 8f, 0f)

/** framer-style keyframes: evenly spaced [values] at progress [p] (0..1). */
private fun keyframeAt(p: Float, values: FloatArray): Float {
    if (p <= 0f) return values.first()
    if (p >= 1f) return values.last()
    val x = p * (values.size - 1)
    val i = x.toInt()
    return values[i] + (values[i + 1] - values[i]) * (x - i)
}

private sealed interface LinkState {
    data object Idle : LinkState
    data object Loading : LinkState
    data object Done : LinkState
    data class Error(val message: String) : LinkState
}

@Composable
fun ItemSheet(
    open: Boolean,
    editing: Item?,
    shared: SharedText?,
    allLists: List<String>,
    defaultList: String?,
    onClose: () -> Unit,
    onSave: (ItemDraft) -> Unit,
    onDelete: (String) -> Unit,
    onToggleDone: (String) -> Unit,
) {
    val c = Wl.c
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(CategoryId.place) }
    var location by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var lists by remember { mutableStateOf(listOf<String>()) }
    var link by remember { mutableStateOf("") }
    var linkState by remember { mutableStateOf<LinkState>(LinkState.Idle) }
    val req = remember { AtomicInteger(0) }
    val shake = remember { Animatable(1f) }
    val titleFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    // Reads the link with the assistant and fills in the form; the user still checks and saves.
    fun importLink(text: String) {
        val id = req.incrementAndGet()
        linkState = LinkState.Loading
        scope.launch {
            try {
                val spot = Ai.spotFromLink(text)
                if (id != req.get()) return@launch
                title = spot.title
                category = spot.category
                location = spot.location
                note = spot.note
                linkState = LinkState.Done
                Haptics.success()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                if (id == req.get()) linkState = LinkState.Error(e.message ?: "Couldn’t reach the assistant")
            } catch (e: Exception) {
                if (id == req.get()) linkState = LinkState.Error("Couldn’t reach the assistant")
            }
        }
    }

    LaunchedEffect(open, editing, shared?.key) {
        if (!open) return@LaunchedEffect
        req.incrementAndGet()
        title = editing?.title ?: ""
        category = editing?.category ?: CategoryId.place
        location = editing?.location ?: ""
        note = editing?.note ?: ""
        lists = if (editing != null) editing.lists.orEmpty() else listOfNotNull(defaultList)
        linkState = LinkState.Idle
        link = ""
        if (editing != null) return@LaunchedEffect
        val text = shared?.text
        if (!text.isNullOrEmpty()) {
            link = text
            importLink(text)
            return@LaunchedEffect
        }
        delay(380)
        runCatching { titleFocus.requestFocus() }
        keyboard?.show()
    }

    fun onLinkInput(value: String) {
        val before = link
        link = value
        if (hasLink(value) && !hasLink(before)) importLink(value)
        if (value.isEmpty()) {
            req.incrementAndGet()
            linkState = LinkState.Idle
        }
    }
    val busy = linkState == LinkState.Loading

    fun submit() {
        if (title.trim().isEmpty()) {
            scope.launch {
                shake.snapTo(0f)
                shake.animateTo(1f, tween(400, easing = LinearEasing))
            }
            runCatching { titleFocus.requestFocus() }
            return
        }
        onSave(
            ItemDraft(
                title = title.trim(),
                category = category,
                location = location.trim().ifEmpty { null },
                note = note.trim().ifEmpty { null },
                lists = lists.ifEmpty { null },
            ),
        )
    }

    Sheet(
        open = open,
        onClose = onClose,
        title = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                SheetTitle(if (editing != null) "Edit " else "New ", "spot")
                if (editing != null) {
                    T(
                        "Added ${SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(editing.createdAt))}",
                        sans(12f, W.Medium, lineHeight = 1.33f),
                        Modifier.padding(bottom = 8.dp),
                        color = c.ink3,
                    )
                }
            }
        },
    ) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (editing == null) {
                Column {
                    val shape = RoundedCornerShape(16.dp)
                    Box(Modifier.fillMaxWidth().height(52.dp).glass(shape), contentAlignment = Alignment.CenterStart) {
                        BasicTextField(
                            value = link,
                            onValueChange = ::onLinkInput,
                            singleLine = true,
                            textStyle = sans(14.5f, W.Medium, color = c.ink),
                            cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                            modifier = Modifier.fillMaxWidth().padding(start = 44.dp, end = 44.dp),
                            decorationBox = { inner ->
                                Box {
                                    if (link.isEmpty()) T1("Paste a reel, Maps or Zomato link", sans(14.5f, W.Medium), color = c.ink3)
                                    inner()
                                }
                            },
                        )
                        Box(Modifier.padding(start = 16.dp)) {
                            if (busy) Spinner(c.accent, size = 18.dp) else Icon(Lucide.Link2, c.accent, size = 18.dp)
                        }
                        if (link.isNotEmpty()) {
                            Box(
                                Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(40.dp).tapArea { onLinkInput("") },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Lucide.X, c.ink3, size = 16.dp) }
                        }
                    }
                    val (msg, color) = when (val s = linkState) {
                        LinkState.Loading -> "Reading the link…" to c.ink3
                        LinkState.Done -> "Filled in from the link — check it and add." to c.ink3
                        is LinkState.Error -> s.message to c.red600
                        LinkState.Idle -> "Or share a link to Wanderlist from any app." to c.ink3
                    }
                    T(msg, sans(12.5f), Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp), color = color)
                }
            }

            // title
            val pulse = if (busy) {
                val t = rememberInfiniteTransition(label = "pulse")
                val a by t.animateFloat(1f, 0.5f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
                a
            } else 1f
            val density = LocalDensity.current
            Box(Modifier.graphicsLayer { alpha = pulse; translationX = with(density) { keyframeAt(shake.value, SHAKE).dp.toPx() } }) {
                Field(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = "Where do you want to go?",
                    textStyle = sans(17f, W.Semibold),
                    maxLength = 80,
                    enabled = !busy,
                    focusRequester = titleFocus,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
            }

            Column {
                Label("Category")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CATEGORIES.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { cat ->
                                CategoryTile(
                                    id = cat.id,
                                    label = cat.label,
                                    active = cat.id == category,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Haptics.tap()
                                    category = cat.id
                                }
                            }
                        }
                    }
                }
            }

            Column {
                Label("Location")
                Field(
                    value = location,
                    onValueChange = { location = it },
                    placeholder = "Area, address or city (optional)",
                    maxLength = 120,
                    leading = { Icon(Lucide.MapPin, c.ink3, size = 18.dp) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
            }

            Column {
                Label("Notes")
                Field(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = "Try the cold brew, go at sunset…",
                    singleLine = false,
                    minLines = 2,
                    maxLength = 240,
                    verticalAlignTop = true,
                    leading = { Icon(Lucide.StickyNote, c.ink3, size = 18.dp) },
                )
            }

            Column {
                Label("Lists")
                ListPicker(allLists, lists) { lists = it }
            }

            Row(
                Modifier
                    .padding(top = 4.dp)
                    .fillMaxWidth()
                    .height(56.dp)
                    .graphicsLayer { alpha = if (busy) 0.5f else 1f }
                    .press(enabled = !busy) { submit() }
                    .inkFill(RoundedCornerShape(16.dp)),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Check, c.paper, size = 20.dp, strokeWidth = 2.6f)
                T(if (editing != null) "Save changes" else "Add to list", sans(16f, W.Bold), color = c.paper)
            }

            if (editing != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val shape = RoundedCornerShape(16.dp)
                    Row(
                        Modifier.weight(1f).height(48.dp).press { onToggleDone(editing.id) }.card(shape),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (editing.done) Lucide.RotateCcw else Lucide.Check, c.ink2, size = 16.dp)
                        T(if (editing.done) "Back to list" else "Been there", sans(14f, W.Semibold, lineHeight = 1.43f), color = c.ink2)
                    }
                    Row(
                        Modifier.weight(1f).height(48.dp).press { onDelete(editing.id) }.background(c.red50, shape),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Lucide.Trash2, c.red600, size = 16.dp)
                        T("Delete", sans(14f, W.Semibold, lineHeight = 1.43f), color = c.red600)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(id: CategoryId, label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Wl.c
    val shape = RoundedCornerShape(16.dp)
    val bg by animateColorAsState(if (active) c.tint(id) else c.surface, tween(200), label = "bg")
    val border by animateColorAsState(if (active) c.catInk(id) else c.line, tween(200), label = "border")
    val text by animateColorAsState(if (active) c.catInk(id) else c.ink2, tween(200), label = "text")
    val scale by animateFloatAsState(if (active) 1.15f else 1f, framerSpring(500f, 18f), label = "scale")
    val wiggle = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active) {
            wiggle.snapTo(0f)
            wiggle.animateTo(1f, tween(450, easing = LinearEasing))
        }
    }
    Column(
        modifier
            .press(scale = 0.94f, onClick = onClick)
            .background(bg, shape)
            .border(1.5.dp, border, shape)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CatArt(id, 30.dp, Modifier.graphicsLayer { scaleX = scale; scaleY = scale; rotationZ = if (active) keyframeAt(wiggle.value, WIGGLE) else 0f })
        T(label, sans(13f, W.Semibold), color = text)
    }
}

@Composable
private fun ListPicker(all: List<String>, value: List<String>, onChange: (List<String>) -> Unit) {
    val c = Wl.c
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val options = (all + value).distinct()

    fun add() {
        val n = name.trim().replace(Regex("\\s+"), " ").take(32)
        if (n.isNotEmpty()) {
            val existing = options.firstOrNull { it.equals(n, ignoreCase = true) } ?: n
            if (existing !in value) onChange(value + existing)
        }
        name = ""
        adding = false
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { l ->
            val on = l in value
            Row(
                Modifier
                    .press(scale = 0.94f) {
                        Haptics.tap()
                        onChange(if (on) value - l else value + l)
                    }
                    .background(if (on) c.ink else c.surface, CircleShape)
                    .border(1.5.dp, if (on) c.ink else c.line, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (on) Icon(Lucide.Check, c.paper, size = 14.dp, strokeWidth = 3f)
                T(l, sans(13.5f, W.Semibold), color = if (on) c.paper else c.ink2)
            }
        }
        if (adding) {
            val focus = remember { FocusRequester() }
            var hadFocus by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            Row(
                Modifier
                    .background(c.surface, CircleShape)
                    .border(1.5.dp, c.accent, CircleShape)
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    singleLine = true,
                    textStyle = sans(13.5f, W.Semibold, color = c.ink),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier
                        .width(144.dp)
                        .focusRequester(focus)
                        .onFocusChanged {
                            if (it.isFocused) hadFocus = true
                            else if (hadFocus) add()
                        },
                    decorationBox = { inner ->
                        Box {
                            if (name.isEmpty()) T1("Goa trip, Date ideas…", sans(13.5f, W.Semibold), color = c.ink3)
                            inner()
                        }
                    },
                )
                Box(
                    Modifier.size(28.dp).background(c.accent, CircleShape).tapArea { add() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Lucide.Plus, Color.White, size = 16.dp, strokeWidth = 2.8f) }
            }
        } else {
            Row(
                Modifier
                    .press(scale = 0.94f) {
                        Haptics.tap()
                        adding = true
                    }
                    .dashed(c.line)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.FolderPlus, c.ink3, size = 16.dp)
                T(if (options.isNotEmpty()) "New list" else "Add to a list", sans(13.5f, W.Semibold), color = c.ink3)
            }
        }
    }
}

/** 1.5px dashed pill border (`border-dashed rounded-full`). */
private fun Modifier.dashed(color: Color): Modifier = this.then(
    Modifier.drawBehindDashed(color),
)

private fun Modifier.drawBehindDashed(color: Color): Modifier = this.drawBehind {
    val w = 1.5.dp.toPx()
    val r = size.height / 2
    drawRoundRect(
        color,
        topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r - w / 2),
        style = androidx.compose.ui.graphics.drawscope.Stroke(
            width = w,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.5.dp.toPx(), 3.dp.toPx())),
        ),
    )
}
