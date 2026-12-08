package com.devrihan.wanderlist.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.data.Invite
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans

private val RowShape = RoundedCornerShape(20.dp)
private val BtnShape = RoundedCornerShape(12.dp)

/** "@name wants to be your buddy" with Decline / Accept. Shared by the list header and Buddies sheet. */
@Composable
fun InviteRow(invite: Invite, onRespond: (String, Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = Wl.c
    HRow(
        12.dp,
        modifier
            .fillMaxWidth()
            .card(RowShape)
            .padding(12.dp),
    ) {
        Avatar(invite.profile, size = 44.dp)
        Column(Modifier.weight(1f)) {
            T1(nameOf(invite.profile), sans(14.5f, W.Bold))
            T("wants to be your buddy", sans(12f), color = c.ink2)
        }
        Box(
            Modifier
                .size(40.dp)
                .press(scale = 0.88f) { onRespond(invite.rowId, false) }
                .background(c.paper2, BtnShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.X, c.ink2, size = 18.dp) }
        HRow(
            6.dp,
            Modifier
                .height(40.dp)
                .press(scale = 0.88f) {
                    Haptics.success()
                    onRespond(invite.rowId, true)
                }
                .gel(BtnShape)
                .padding(horizontal = 14.dp),
        ) {
            Icon(Lucide.Check, Color.White, size = 16.dp, strokeWidth = 3f)
            T("Accept", sans(13f, W.Bold), color = Color.White)
        }
    }
}
