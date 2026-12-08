package com.devrihan.wanderlist.ui.sheets

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Buddy
import com.devrihan.wanderlist.data.Invite
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.ui.Avatar
import com.devrihan.wanderlist.ui.Field
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.InviteRow
import com.devrihan.wanderlist.ui.Label
import com.devrihan.wanderlist.ui.ProfileEditor
import com.devrihan.wanderlist.ui.ProfileUpdate
import com.devrihan.wanderlist.ui.Sheet
import com.devrihan.wanderlist.ui.SheetTitle
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.T1
import com.devrihan.wanderlist.ui.card
import com.devrihan.wanderlist.ui.gel
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.LucideIcon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.Spinner
import com.devrihan.wanderlist.ui.nameOf
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.shareText
import com.devrihan.wanderlist.ui.shortName
import com.devrihan.wanderlist.ui.tapArea
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val APP_LINK = "https://github.com/devrihan/wanderlist/releases/latest"
private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

fun shareInvite(context: Context, email: String, me: Profile) {
    val text = "I added you as my Wanderlist buddy 🗺️ — let's plan weekends together! Get the app: $APP_LINK and sign in with Google using $email. I'm @${me.username}."
    shareText(context, "Join me on Wanderlist", text, "Send invite")
}

private enum class Mode { main, edit }

@Composable
fun BuddiesSheet(
    open: Boolean,
    onClose: () -> Unit,
    me: Profile,
    buddies: List<Buddy>,
    incoming: List<Invite>,
    outgoing: List<Invite>,
    onInvite: suspend (String) -> String,
    onRespond: (String, Boolean) -> Unit,
    onRemove: (String) -> Unit,
    onSaveProfile: suspend (ProfileUpdate) -> Unit,
    onSignOut: () -> Unit,
    toast: (String) -> Unit,
) {
    val c = Wl.c
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(Mode.main) }
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(open) {
        if (!open) {
            mode = Mode.main
            err = null
            confirmRemove = null
        }
    }

    fun invite() {
        val v = email.trim().lowercase()
        if (!EMAIL.matches(v)) {
            err = "Enter a valid email"
            return
        }
        busy = true
        err = null
        scope.launch {
            try {
                val res = onInvite(v)
                Haptics.success()
                email = ""
                if (res == "accepted") toast("They'd already invited you — you're buddies now 🎉")
                else {
                    toast("Invite sent ✉️")
                    shareInvite(context, v, me)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                err = e.message ?: "Could not send invite"
            } finally {
                busy = false
            }
        }
    }

    Sheet(
        open = open,
        onClose = onClose,
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (mode == Mode.edit) {
                    val enter = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { enter.animateTo(1f, tween(200)) }
                    val px = with(LocalDensity.current) { 8.dp.toPx() }
                    Box(
                        Modifier
                            .offset(x = (-8).dp)
                            .graphicsLayer { alpha = enter.value; translationX = (1 - enter.value) * px }
                            .press(scale = 0.9f) { mode = Mode.main }
                            .size(36.dp),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.ArrowLeft, c.ink2, size = 20.dp) }
                }
                SheetTitle("Your ", if (mode == Mode.edit) "look" else "buddies")
            }
        },
    ) {
        val slidePx = with(LocalDensity.current) { 30.dp.roundToPx() }
        AnimatedContent(
            targetState = mode,
            transitionSpec = {
                // edit slides in from the right and leaves to the right; main from/to the left
                val inDir = if (targetState == Mode.edit) 1 else -1
                val outDir = if (initialState == Mode.edit) 1 else -1
                (fadeIn(tween(220)) + slideInHorizontally(tween(220)) { inDir * slidePx }) togetherWith
                    (fadeOut(tween(150)) + slideOutHorizontally(tween(150)) { outDir * slidePx })
            },
            label = "buddies-mode",
        ) { m ->
            if (m == Mode.edit) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    ProfileEditor(me, "Save") { x ->
                        onSaveProfile(x)
                        mode = Mode.main
                        toast("Profile updated")
                    }
                }
            } else {
                Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    // me
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .press(scale = 0.98f) {
                                Haptics.tap()
                                mode = Mode.edit
                            }
                            .card(RoundedCornerShape(24.dp))
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(me, 56.dp)
                        Column(Modifier.weight(1f)) {
                            T1("@${me.username}", sans(17f, W.Bold, tracking = -0.025f))
                            T1(me.email, sans(13f), color = c.ink3)
                        }
                        Box(Modifier.size(36.dp).background(c.paper2, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Lucide.Pencil, c.ink2, size = 16.dp)
                        }
                    }

                    if (incoming.isNotEmpty()) {
                        Section("Invites for you") {
                            incoming.forEach { inv -> androidx.compose.runtime.key(inv.rowId) { InviteRow(inv, onRespond) } }
                        }
                    }

                    Section("Add a buddy") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field(
                                value = email,
                                onValueChange = {
                                    email = it
                                    err = null
                                },
                                placeholder = "Their Google email",
                                modifier = Modifier.weight(1f),
                                height = 48.dp,
                                leading = { Icon(Lucide.Mail, c.ink3, size = 18.dp) },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Send,
                                ),
                                keyboardActions = KeyboardActions(onSend = { if (!busy && email.isNotBlank()) invite() }),
                            )
                            val disabled = busy || email.isBlank()
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .graphicsLayer { alpha = if (disabled) 0.5f else 1f }
                                    .press(enabled = !disabled, scale = 0.9f) { invite() }
                                    .gel(RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (busy) Spinner(Color.White, size = 20.dp) else Icon(Lucide.Send, Color.White, size = 20.dp)
                            }
                        }
                        T(
                            err ?: "They sign in with this email, accept your invite, and you both see and edit each other’s spots.",
                            sans(12.5f),
                            Modifier.padding(horizontal = 4.dp),
                            color = if (err != null) c.red600 else c.ink3,
                        )
                    }

                    if (outgoing.isNotEmpty()) {
                        Section("Waiting for them") {
                            outgoing.forEach { inv ->
                                androidx.compose.runtime.key(inv.rowId) {
                                    Row(
                                        Modifier.fillMaxWidth().card(RoundedCornerShape(20.dp)).padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (inv.profile != null) Avatar(inv.profile, 40.dp)
                                        else Box(Modifier.size(40.dp).background(c.paper2, CircleShape), contentAlignment = Alignment.Center) {
                                            Icon(Lucide.Mail, c.ink3, size = 18.dp)
                                        }
                                        Column(Modifier.weight(1f)) {
                                            T1(inv.profile?.username?.let { "@$it" } ?: inv.email, sans(14.5f, W.Bold))
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                PulseDot(c.amber400)
                                                T(if (inv.profile != null) "Hasn’t accepted yet" else "Hasn’t joined yet", sans(12f), color = c.ink3)
                                            }
                                        }
                                        IconBtn(Lucide.Share2) { shareInvite(context, inv.email, me) }
                                        IconBtn(Lucide.X) { onRemove(inv.rowId) }
                                    }
                                }
                            }
                        }
                    }

                    Section("Buddies${if (buddies.isNotEmpty()) " · ${buddies.size}" else ""}") {
                        if (buddies.isEmpty()) {
                            Box(
                                Modifier.fillMaxWidth().dashedBox(c.line, 20.dp).padding(horizontal = 16.dp, vertical = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                T(
                                    "No buddies yet. Invite someone you go out with 👯",
                                    sans(13.5f).copy(textAlign = TextAlign.Center),
                                    color = c.ink2,
                                )
                            }
                        } else {
                            buddies.forEach { b ->
                                androidx.compose.runtime.key(b.rowId) {
                                    Row(
                                        Modifier.fillMaxWidth().card(RoundedCornerShape(20.dp)).padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Avatar(b.profile, 44.dp)
                                        Column(Modifier.weight(1f)) {
                                            T1(nameOf(b.profile), sans(15f, W.Bold))
                                            T1(b.profile.displayName ?: b.profile.email, sans(12f), color = c.ink3)
                                        }
                                        AnimatedContent(
                                            targetState = confirmRemove == b.rowId,
                                            transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.9f)) togetherWith fadeOut() },
                                            label = "confirm",
                                        ) { confirming ->
                                            if (confirming) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    SmallBtn("Keep", c.paper2, c.ink2) { confirmRemove = null }
                                                    SmallBtn("Remove", c.red50, c.red600) {
                                                        onRemove(b.rowId)
                                                        confirmRemove = null
                                                        toast("Removed ${shortName(b.profile)}")
                                                    }
                                                }
                                            } else {
                                                IconBtn(Lucide.UserMinus) { confirmRemove = b.rowId }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        Modifier.padding(top = 4.dp).fillMaxWidth().height(48.dp).tapArea(onClick = onSignOut),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Lucide.LogOut, c.ink3, size = 16.dp)
                        T("Sign out", sans(14f, W.Bold), color = c.ink3)
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Label(title)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun IconBtn(icon: LucideIcon, onClick: () -> Unit) {
    val c = Wl.c
    Box(
        Modifier
            .press(scale = 0.88f) {
                Haptics.tap()
                onClick()
            }
            .size(36.dp)
            .background(c.paper2, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, c.ink2, size = 16.dp) }
}

@Composable
private fun SmallBtn(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .tapArea(onClick = onClick)
            .background(bg, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) { T(text, sans(12.5f, W.Bold), color = fg) }
}

/** Amber status dot fading 1 → 0.3 → 1 every 1.6 s. */
@Composable
private fun PulseDot(color: Color) {
    val t = rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(1f, 0.3f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "dot")
    Box(Modifier.size(6.dp).graphicsLayer { alpha = a }.background(color, CircleShape))
}

/** `border-2 border-dashed rounded-[r]`. */
private fun Modifier.dashedBox(color: Color, radius: Dp): Modifier = drawBehind {
    val w = 2.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx() - w / 2),
        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}
