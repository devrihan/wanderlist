package com.devrihan.wanderlist.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans

/** Plain text with a web-like style (no Material defaults). */
@Composable
fun T(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
) {
    BasicText(
        text,
        modifier,
        style = if (color != Color.Unspecified) style.copy(color = color) else if (style.color == Color.Unspecified) style.copy(color = Wl.c.ink) else style,
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
    )
}

@Composable
fun T(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    BasicText(
        text,
        modifier,
        style = if (color != Color.Unspecified) style.copy(color = color) else if (style.color == Color.Unspecified) style.copy(color = Wl.c.ink) else style,
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** `truncate` */
@Composable
fun T1(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified) =
    T(text, style, modifier, color, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false)

/** Section label: 12px bold, wide tracking, uppercase, ink-3 (`mb-2 px-1`). */
@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    T(
        text.uppercase(),
        sans(12f, W.Bold, tracking = 0.08f),
        modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
        color = Wl.c.ink3,
    )
}

/** The pill toggle (52×32, white knob). */
@Composable
fun WlSwitch(on: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val c = Wl.c
    val track by animateColorAsState(if (on) c.accent else c.ink.copy(alpha = 0.15f), tween(300), label = "track")
    val x by animateDpAsState(if (on) 20.dp else 0.dp, framerSpring(600f, 32f), label = "knob")
    var m = modifier
        .width(52.dp)
        .height(32.dp)
        .background(track, CircleShape)
        .padding(4.dp)
    if (onChange != null) m = m.tapArea { onChange(!on) }
    Box(m) {
        Box(
            Modifier
                .offset(x = x)
                .size(24.dp)
                .dropShadow(CircleShape, Shadow(3.dp, Color.Black.copy(alpha = 0.1f), offset = DpOffset(0.dp, 1.dp)))
                .background(Color.White, CircleShape),
        )
    }
}

/**
 * The web's `.field` input: surface fill, 1.5px line border, 16px radius, accent border and
 * soft ring while focused.
 */
@Composable
fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = sans(15f),
    leading: (@Composable BoxScope.() -> Unit)? = null,
    trailing: (@Composable BoxScope.() -> Unit)? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLength: Int = Int.MAX_VALUE,
    enabled: Boolean = true,
    height: Dp? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    focusRequester: FocusRequester? = null,
    radius: Dp = 16.dp,
    startPadding: Dp = if (leading != null) 44.dp else 16.dp,
    endPadding: Dp = 16.dp,
    verticalAlignTop: Boolean = false,
) {
    val c = Wl.c
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(radius)
    val border by animateColorAsState(if (focused) c.accent else c.line, tween(200), label = "border")
    val ring by animateColorAsState(if (focused) Color(255, 79, 139).copy(alpha = 0.16f) else Color.Transparent, tween(200), label = "ring")
    val style = textStyle.copy(color = c.ink)
    var box = modifier
        .fillMaxWidth()
        .dropShadow(shape, Shadow(0.dp, ring, spread = 4.dp))
        .background(c.surface, shape)
        .border(1.5.dp, border, shape)
    if (height != null) box = box.height(height)
    Box(box, contentAlignment = if (verticalAlignTop) Alignment.TopStart else Alignment.CenterStart) {
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(if (it.length > maxLength) it.take(maxLength) else it) },
            modifier = Modifier
                .fillMaxWidth()
                .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }
                .padding(start = startPadding, end = endPadding, top = if (height == null) 14.dp else 0.dp, bottom = if (height == null) 14.dp else 0.dp),
            enabled = enabled,
            textStyle = style,
            singleLine = singleLine,
            minLines = minLines,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            interactionSource = source,
            cursorBrush = SolidColor(c.accent),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) T(placeholder, style, color = c.ink3, maxLines = if (singleLine) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            },
        )
        if (leading != null) Box(Modifier.padding(start = 16.dp, top = if (verticalAlignTop) 16.dp else 0.dp), content = leading)
        if (trailing != null) Box(Modifier.align(if (verticalAlignTop) Alignment.TopEnd else Alignment.CenterEnd), content = trailing)
    }
}

/** A row that lays its children out with the web's `gap-*`. */
@Composable
fun HRow(gap: Dp, modifier: Modifier = Modifier, alignment: Alignment.Vertical = Alignment.CenterVertically, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(gap), verticalAlignment = alignment, content = content)
