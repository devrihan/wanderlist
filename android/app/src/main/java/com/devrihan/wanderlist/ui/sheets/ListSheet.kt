package com.devrihan.wanderlist.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.ui.Field
import com.devrihan.wanderlist.ui.HRow
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.Sheet
import com.devrihan.wanderlist.ui.SheetTitle
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.rememberLast
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans

private val Shape16 = RoundedCornerShape(16.dp)
private val SPACES = Regex("""\s+""")

/** Rename or delete a collection. [name] null = closed. */
@Composable
fun ListSheet(
    name: String?,
    count: Int,
    taken: List<String>,
    onClose: () -> Unit,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val c = Wl.c
    val shown = rememberLast(name) ?: ""
    var value by remember { mutableStateOf(shown) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(name) {
        if (name != null) {
            value = name
            confirm = false
        }
    }

    val next = value.trim().replace(SPACES, " ").take(32)
    val clash = next.lowercase() != shown.lowercase() && taken.any { it.lowercase() == next.lowercase() }
    val canSave = next.isNotEmpty() && !clash
    val submit = {
        if (canSave) {
            if (next != shown) onRename(shown, next)
            onClose()
        }
    }

    Sheet(open = name != null, onClose = onClose, title = { SheetTitle("Edit ", "list") }) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column {
                Field(
                    value,
                    { value = it },
                    placeholder = "",
                    textStyle = sans(17f, W.Semibold),
                    maxLength = 32,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                T(
                    if (clash) "You already have a list with that name" else "$count spot${if (count == 1) "" else "s"} · buddies see your lists too",
                    sans(12.5f),
                    Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp),
                    color = if (clash) c.red600 else c.ink3,
                )
            }
            HRow(
                8.dp,
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .alpha(if (canSave) 1f else 0.5f)
                    .press(enabled = canSave) { submit() }
                    .inkFill(Shape16),
            ) {
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Icon(Lucide.Check, c.paper, size = 20.dp, strokeWidth = 2.6f)
                T("Save", sans(16f, W.Bold), color = c.paper)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
            HRow(
                8.dp,
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .press {
                        if (!confirm) {
                            Haptics.tap()
                            confirm = true
                        } else {
                            Haptics.thud()
                            onDelete(shown)
                            onClose()
                        }
                    }
                    .background(c.red50, Shape16),
                alignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Icon(Lucide.Trash2, c.red600, size = 16.dp)
                T(
                    if (confirm) "Tap again to delete (spots stay on your list)" else "Delete list",
                    sans(14f, W.Semibold, lineHeight = 20f / 14f),
                    color = c.red600,
                    maxLines = 1,
                )
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        }
    }
}
