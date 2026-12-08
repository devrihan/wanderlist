package com.devrihan.wanderlist.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.devrihan.wanderlist.ui.LocStatus
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * The phone's position, only while the app is open and never stored. It's read quietly on
 * start if permission was already given; otherwise only after the user asks (Near me, map).
 */
class MyLocation internal constructor(private val context: Context) {
    var here by mutableStateOf<LatLng?>(null); private set
    var status by mutableStateOf(LocStatus.idle); private set
    internal var askPermission: (suspend () -> Boolean)? = null

    private fun granted() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    suspend fun read(ask: Boolean): LatLng? {
        if (!granted()) {
            if (!ask) return null
            status = LocStatus.asking
            val ok = askPermission?.invoke() ?: false
            if (!ok) {
                status = LocStatus.denied
                return null
            }
        }
        if (ask) status = LocStatus.asking
        val p = withTimeoutOrNull(12_000) { current() }
        return if (p != null) {
            here = p
            status = LocStatus.ok
            p
        } else {
            status = LocStatus.error
            null
        }
    }

    /** Ask for the location; null if refused or unavailable. */
    suspend fun request(): LatLng? = read(true)

    @SuppressLint("MissingPermission")
    private suspend fun current(): LatLng? = suspendCancellableCoroutine { cont ->
        val client = LocationServices.getFusedLocationProviderClient(context)
        val req = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setMaxUpdateAgeMillis(120_000)
            .setDurationMillis(12_000)
            .build()
        try {
            client.getCurrentLocation(req, null)
                .addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc?.let { LatLng(it.latitude, it.longitude) }) }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        } catch (e: SecurityException) {
            if (cont.isActive) cont.resume(null)
        }
    }
}

@Composable
fun rememberMyLocation(): MyLocation {
    val context = LocalContext.current
    val loc = remember { MyLocation(context.applicationContext) }
    var waiting by remember { mutableStateOf<CompletableDeferred<Boolean>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        waiting?.complete(result.values.any { it })
        waiting = null
    }
    loc.askPermission = {
        val d = CompletableDeferred<Boolean>()
        waiting = d
        launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        d.await()
    }
    LaunchedEffect(Unit) { loc.read(false) }
    return loc
}
