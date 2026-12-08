package com.devrihan.wanderlist.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.ui.ProfileEditor
import com.devrihan.wanderlist.ui.ProfileUpdate
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.theme.Serif
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.delay

/** Fade + rise in once, like `initial={{ opacity: 0, y }} animate={{ opacity: 1, y: 0 }}`. */
@Composable
internal fun Modifier.entrance(delayMs: Long = 0, dy: Dp = 0.dp, spec: AnimationSpec<Float> = framerSpring(300f, 30f)): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) delay(delayMs)
        p.animateTo(1f, spec)
    }
    val px = with(LocalDensity.current) { dy.toPx() }
    return graphicsLayer {
        alpha = p.value.coerceIn(0f, 1f)
        translationY = (1f - p.value) * px
    }
}

@Composable
fun Onboarding(profile: Profile, onSave: suspend (ProfileUpdate) -> Unit) {
    val c = Wl.c
    val first = profile.displayName?.split(" ")?.firstOrNull()?.takeIf { it.isNotEmpty() }
    Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 512.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            Spacer(Modifier.height(12.dp))
            Column(Modifier.padding(top = 24.dp, bottom = 24.dp).entrance(dy = 14.dp)) {
                T(
                    "Welcome${if (first != null) ", $first" else ""} 👋".uppercase(),
                    sans(13f, W.Bold, tracking = 0.1f),
                    color = c.accent,
                )
                T(
                    buildAnnotatedString {
                        append("Make it")
                        withStyle(
                            SpanStyle(
                                fontFamily = Serif,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Normal,
                                fontSize = 44.sp,
                                letterSpacing = TextUnit.Unspecified,
                                color = c.accent,
                            ),
                        ) { append(" yours") }
                    },
                    sans(36f, W.Extrabold, lineHeight = 1.02f, tracking = -0.035f),
                    Modifier.padding(top = 8.dp),
                )
                T(
                    "Pick a username and an avatar — buddies will see them next to your spots.",
                    sans(14.5f),
                    Modifier.padding(top = 8.dp),
                    color = c.ink2,
                )
            }
            Box(Modifier.entrance(delayMs = 100, dy = 20.dp)) {
                ProfileEditor(profile, "Let's go", onSave)
            }
            Spacer(Modifier.height(12.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}
