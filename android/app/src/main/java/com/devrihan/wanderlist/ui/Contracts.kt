package com.devrihan.wanderlist.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.devrihan.wanderlist.data.CategoryId

/** Location permission / lookup state (geo.ts LocStatus). */
enum class LocStatus { idle, asking, ok, denied, error }

enum class ThemePref { light, dark, system }

enum class PinMode { set, unlock }

/** Notification permission as the web app named it: granted | denied | prompt. */
typealias Permission = String

/** Private-mode controls shown in Settings (absent while private mode is on). */
@Immutable
data class PrivacyControls(val hasPin: Boolean, val onSetPin: () -> Unit, val onRemovePin: () -> Unit)

/** What the add/edit sheet saves. */
@Immutable
data class ItemDraft(
    val title: String,
    val category: CategoryId,
    val note: String? = null,
    val location: String? = null,
    val lists: List<String>? = null,
)

/** Text shared from another app; [key] changes for each new share. */
@Immutable
data class SharedText(val text: String, val key: Long)

/** Profile fields the editor saves. */
@Immutable
data class ProfileUpdate(val username: String, val avatarStyle: String, val avatarSeed: String)

/** Opens a link in the browser / Maps (the web's `<a target="_blank">`). */
fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}

/** The system share sheet (Capacitor Share.share). */
fun shareText(context: Context, title: String, text: String, chooserTitle: String? = null) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TITLE, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(send, chooserTitle ?: title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}
