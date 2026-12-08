package com.devrihan.wanderlist.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Backend
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.Spinner
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Normalizer

private val DIACRITICS = Regex("[̀-ͯ]")
private val NOT_ALLOWED = Regex("[^a-z0-9_.]")
private val VALID = Regex("^[a-z0-9_.]{3,20}$")

private fun clean(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(DIACRITICS, "").replace(NOT_ALLOWED, "").take(20)

fun suggestUsername(p: Profile): String {
    val first = p.displayName?.split(" ")?.firstOrNull()?.takeIf { it.isNotEmpty() } ?: p.email.substringBefore("@")
    val base = clean(first)
    return if (base.length >= 3) base else "${base}wander".take(20)
}

private enum class Check { idle, checking, ok, taken, invalid }

/** Lets a row scroll edge to edge inside a 24dp-padded parent (`-mx-6 px-6`). */
internal fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = (by * 2).roundToPx()
    val max = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth
    val p = measurable.measure(constraints.copy(minWidth = max, maxWidth = max))
    layout(constraints.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

/** `ring-[N] ring-<color>`: an outline drawn outside the circle. */
private fun Modifier.outerRing(color: Color, width: Dp): Modifier = drawBehind {
    drawCircle(color, radius = size.minDimension / 2 + width.toPx())
}

@Composable
fun ProfileEditor(profile: Profile, cta: String, onSave: suspend (ProfileUpdate) -> Unit) {
    val c = Wl.c
    var username by remember { mutableStateOf(profile.username ?: suggestUsername(profile)) }
    var style by remember { mutableStateOf(profile.avatarStyle) }
    var seed by remember { mutableStateOf(profile.avatarSeed) }
    var seeds by remember { mutableStateOf(List(7) { randomSeed() }) }
    var spin by remember { mutableIntStateOf(0) }
    var check by remember { mutableStateOf(Check.idle) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val valid = VALID.matches(username)

    LaunchedEffect(username, valid, profile.username) {
        if (!valid) {
            check = if (username.isNotEmpty()) Check.invalid else Check.idle
            return@LaunchedEffect
        }
        if (username == profile.username) {
            check = Check.ok
            return@LaunchedEffect
        }
        check = Check.checking
        delay(350)
        check = try {
            if (Backend.usernameAvailable(username)) Check.ok else Check.taken
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Check.idle
        }
    }

    val options = (listOf(seed) + seeds.filter { it != seed }).take(8)

    fun save() {
        if (!valid || check == Check.taken) return
        saving = true
        error = null
        scope.launch {
            try {
                onSave(ProfileUpdate(username, style, seed))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Could not save"
            } finally {
                saving = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // big avatar
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box {
                AnimatedContent(
                    targetState = style to seed,
                    transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
                    contentAlignment = Alignment.Center,
                    label = "avatar",
                ) { (st, sd) ->
                    val spring = framerSpring<Float>(380f, 22f)
                    val scale by transition.animateFloat({ spring }, label = "s") { if (it == EnterExitState.Visible) 1f else 0.6f }
                    val alpha by transition.animateFloat({ spring }, label = "a") { if (it == EnterExitState.Visible) 1f else 0f }
                    val rot by transition.animateFloat({ spring }, label = "r") {
                        when (it) {
                            EnterExitState.PreEnter -> -20f
                            EnterExitState.Visible -> 0f
                            EnterExitState.PostExit -> 20f
                        }
                    }
                    Box(
                        Modifier
                            .graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha.coerceIn(0f, 1f); rotationZ = rot }
                            .dropShadow(CircleShape, Shadow(25.dp, c.ink.copy(alpha = 0.15f), spread = (-5).dp, offset = DpOffset(0.dp, 20.dp)))
                            .paperRing(4.dp)
                            .size(128.dp),
                    ) { AvatarImg(st, sd, Modifier.fillMaxSize()) }
                }
                val turn by animateFloatAsState(spin * 360f, framerSpring(200f, 14f), label = "dice")
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(4.dp, 4.dp)
                        .press(scale = 0.85f) {
                            Haptics.thud()
                            spin++
                            seed = randomSeed()
                            seeds = List(7) { randomSeed() }
                        }
                        .paperRing(4.dp)
                        .size(44.dp)
                        .gel(CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Lucide.Dices, Color.White, size = 20.dp, rotation = turn) }
            }
        }

        // style
        Column {
            Label("Style")
            Row(
                Modifier
                    .bleed(24.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 0.dp)
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AVATAR_STYLES.forEach { st ->
                    val on = st.key == style
                    val shape = RoundedCornerShape(16.dp)
                    val border by animateColorAsState(if (on) c.accent else c.line, tween(200), label = "b")
                    val bg by animateColorAsState(if (on) c.accent.copy(alpha = 0.08f) else c.surface, tween(200), label = "bg")
                    Column(
                        Modifier
                            .press(scale = 0.92f) {
                                Haptics.tap()
                                style = st.key
                            }
                            .background(bg, shape)
                            .border(1.5.dp, border, shape)
                            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AvatarImg(st.key, seed, Modifier.size(48.dp))
                        T(st.label, sans(11.5f, W.Bold), color = if (on) c.accentInk else c.ink3)
                    }
                }
            }
        }

        // variations
        Column {
            Label("Pick a look")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                options.chunked(4).forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEachIndexed { col, s ->
                            val i = r * 4 + col
                            androidx.compose.runtime.key(s) {
                                val pop = remember { Animatable(0f) }
                                LaunchedEffect(Unit) {
                                    delay(i * 30L)
                                    pop.animateTo(1f, framerSpring(400f, 22f))
                                }
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .graphicsLayer {
                                            val v = 0.6f + 0.4f * pop.value
                                            scaleX = v; scaleY = v; alpha = pop.value.coerceIn(0f, 1f)
                                        }
                                        .press(scale = 0.9f) {
                                            Haptics.tap()
                                            seed = s
                                        }
                                        .let { if (s == seed) it.outerRing(c.accent, 3.dp) else it }
                                        .padding(2.dp),
                                ) { AvatarImg(style, s, Modifier.fillMaxSize()) }
                            }
                        }
                        repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // username
        Column {
            Label("Username")
            Field(
                value = username,
                onValueChange = { username = clean(it) },
                placeholder = "yourname",
                textStyle = sans(16f, W.Bold),
                endPadding = 44.dp,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done,
                ),
                leading = { Icon(Lucide.AtSign, c.ink3, size = 18.dp) },
                trailing = {
                    Box(Modifier.padding(end = 16.dp)) {
                        when (check) {
                            Check.checking -> Spinner(c.ink3, size = 18.dp)
                            Check.ok -> Icon(Lucide.Check, c.emerald600, size = 18.dp, strokeWidth = 3f)
                            Check.taken, Check.invalid -> Icon(Lucide.X, c.red500, size = 18.dp, strokeWidth = 3f)
                            Check.idle -> {}
                        }
                    }
                },
            )
            val bad = check == Check.taken || check == Check.invalid
            T(
                when (check) {
                    Check.taken -> "That one is taken — try another"
                    Check.invalid -> "3–20 characters: letters, numbers, _ or ."
                    else -> "This is how buddies will see you"
                },
                sans(12.5f),
                Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
                color = if (bad) c.red600 else c.ink3,
            )
        }

        error?.let {
            T(it, sans(13f).copy(textAlign = TextAlign.Center), Modifier.fillMaxWidth(), color = c.red600)
        }

        val disabled = !valid || check == Check.taken || check == Check.checking || saving
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .graphicsLayer { alpha = if (disabled) 0.5f else 1f }
                .press(enabled = !disabled) { save() }
                .inkFill(RoundedCornerShape(16.dp)),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (saving) Spinner(c.paper, size = 20.dp) else Icon(Lucide.Check, c.paper, size = 20.dp, strokeWidth = 2.6f)
            T(cta, sans(16f, W.Bold), color = c.paper)
        }
    }
}
