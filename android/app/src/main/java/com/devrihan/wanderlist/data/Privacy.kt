package com.devrihan.wanderlist.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Private mode: hides the real list, buddies and profile behind a blank-looking app.
 * State lives only on this device; the PIN is stored salted + hashed (same scheme as the web
 * app, so a PIN set before the update still works).
 */
class Privacy {
    @Serializable
    private data class Stored(val on: Boolean = false, val pinHash: String? = null, val salt: String? = null)

    private var state by mutableStateOf(load())

    val on: Boolean get() = state.on
    val hasPin: Boolean get() = state.pinHash != null

    private fun load(): Stored {
        val s = Prefs.load(KEY, Stored.serializer(), Stored())
        // Never stay locked without a PIN to unlock with.
        return if (s.pinHash != null) s else s.copy(on = false)
    }

    private fun commit(next: Stored) {
        state = next
        Prefs.save(KEY, Stored.serializer(), next)
    }

    /** Set (or replace) the PIN. Optionally turn private mode on at the same time. */
    fun setPin(pin: String, turnOn: Boolean = false) {
        val salt = newSalt()
        commit(Stored(on = turnOn || state.on, pinHash = hash(pin, salt), salt = salt))
    }

    fun removePin() = commit(Stored())

    fun enable() {
        if (state.pinHash == null) return
        commit(state.copy(on = true))
    }

    /** Returns true and turns private mode off when the PIN matches. */
    fun unlock(pin: String): Boolean {
        val h = state.pinHash ?: return false
        val salt = state.salt ?: return false
        if (hash(pin, salt) != h) return false
        commit(state.copy(on = false))
        return true
    }

    private companion object {
        const val KEY = "privacy"

        fun hash(pin: String, salt: String): String =
            MessageDigest.getInstance("SHA-256").digest("$salt:$pin".toByteArray()).joinToString("") { "%02x".format(it) }

        fun newSalt(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    }
}
