package com.devrihan.wanderlist.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans

data class AvatarStyleDef(val key: String, val label: String, val slug: String)

/** Same styles (and order) as the web app's AVATAR_STYLES. */
val AVATAR_STYLES = listOf(
    AvatarStyleDef("notionists", "Sketch", "notionists"),
    AvatarStyleDef("adventurer", "Adventurer", "adventurer"),
    AvatarStyleDef("lorelei", "Lorelei", "lorelei"),
    AvatarStyleDef("bigSmile", "Smiley", "big-smile"),
    AvatarStyleDef("funEmoji", "Emoji", "fun-emoji"),
    AvatarStyleDef("thumbs", "Thumbs", "thumbs"),
)

private const val BACKGROUNDS = "ffd9c7,ffe9b8,e6deff,ddf3e4,e3ecf7,fbd5e5,f1e4d3"

/** DiceBear renders the same avatar for a style + seed as the web app's bundled library did. */
fun avatarUrl(style: String, seed: String): String {
    val slug = AVATAR_STYLES.firstOrNull { it.key == style }?.slug ?: "notionists"
    return "https://api.dicebear.com/9.x/$slug/svg?seed=${Uri.encode(seed)}&backgroundColor=$BACKGROUNDS&backgroundType=solid&radius=50"
}

fun randomSeed(): String = (1..8).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")

/** A bare avatar image (paper-2 placeholder while it loads). */
@Composable
fun AvatarImg(style: String, seed: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).background(Wl.c.paper2)) {
        AsyncImage(
            model = avatarUrl(style, seed),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
    }
}

/** `ring-2 ring-paper`: a 2px paper outline drawn outside the circle. */
@Composable
fun Modifier.paperRing(width: Dp = 2.dp): Modifier {
    val paper = Wl.c.paper
    val w = with(LocalDensity.current) { width.toPx() }
    return drawBehind { drawCircle(paper, radius = size.minDimension / 2 + w) }
}

@Composable
fun Avatar(profile: Profile?, size: Dp = 36.dp, ring: Boolean = false, modifier: Modifier = Modifier) {
    val c = Wl.c
    Box(
        modifier
            .let { if (ring) it.paperRing() else it }
            .size(size)
            .clip(CircleShape)
            .background(c.paper2),
        contentAlignment = Alignment.Center,
    ) {
        if (profile != null && profile.avatarSeed.isNotEmpty()) {
            AsyncImage(
                model = avatarUrl(profile.avatarStyle, profile.avatarSeed),
                contentDescription = profile.username?.let { "@$it" } ?: "avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else if (profile == null) {
            T("?", sans(size.value * 0.45f), color = c.ink3)
        }
    }
}

@Composable
fun AvatarStack(profiles: List<Profile>, size: Dp = 28.dp, max: Int = 3) {
    val c = Wl.c
    val shown = profiles.take(max)
    val extra = profiles.size - shown.size
    // Overlap by 32% of the size, first on top.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(-(size * 0.32f))) {
        shown.forEachIndexed { i, p ->
            Avatar(p, size, ring = true, modifier = Modifier.zIndex((max - i).toFloat()))
        }
        if (extra > 0) {
            Box(
                Modifier
                    .paperRing()
                    .size(size)
                    .background(c.ink, CircleShape),
                contentAlignment = Alignment.Center,
            ) { T("+$extra", sans(11f, W.Bold), color = c.paper) }
        }
    }
}

fun nameOf(p: Profile?): String =
    p?.username?.let { "@$it" } ?: p?.displayName?.takeIf { it.isNotEmpty() } ?: p?.email?.takeIf { it.isNotEmpty() } ?: "Someone"

fun shortName(p: Profile?): String =
    p?.username ?: p?.displayName?.split(" ")?.firstOrNull()?.takeIf { it.isNotEmpty() } ?: p?.email?.substringBefore("@")?.takeIf { it.isNotEmpty() } ?: "Someone"
