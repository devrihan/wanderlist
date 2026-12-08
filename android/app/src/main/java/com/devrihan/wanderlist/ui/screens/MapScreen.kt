package com.devrihan.wanderlist.ui.screens

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.devrihan.wanderlist.data.CategoryId
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.LatLng
import com.devrihan.wanderlist.data.catOf
import com.devrihan.wanderlist.logic.distanceTo
import com.devrihan.wanderlist.logic.formatKm
import com.devrihan.wanderlist.logic.geoQuery
import com.devrihan.wanderlist.logic.mapsUrl
import com.devrihan.wanderlist.logic.needsGeo
import com.devrihan.wanderlist.logic.posOf
import com.devrihan.wanderlist.logic.priceTag
import com.devrihan.wanderlist.logic.weekendWarning
import com.devrihan.wanderlist.ui.Art
import com.devrihan.wanderlist.ui.CatArt
import com.devrihan.wanderlist.ui.Haptics
import com.devrihan.wanderlist.ui.LocStatus
import com.devrihan.wanderlist.ui.T
import com.devrihan.wanderlist.ui.T1
import com.devrihan.wanderlist.ui.art
import com.devrihan.wanderlist.ui.artOps
import com.devrihan.wanderlist.ui.drawArt
import com.devrihan.wanderlist.ui.framerSpring
import com.devrihan.wanderlist.ui.glass
import com.devrihan.wanderlist.ui.icons.Icon
import com.devrihan.wanderlist.ui.icons.Lucide
import com.devrihan.wanderlist.ui.icons.Spinner
import com.devrihan.wanderlist.ui.inkFill
import com.devrihan.wanderlist.ui.openUrl
import com.devrihan.wanderlist.ui.press
import com.devrihan.wanderlist.ui.tapArea
import com.devrihan.wanderlist.ui.theme.TIGHT
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.WlColors
import com.devrihan.wanderlist.ui.theme.sans
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private data class Pt(val item: Item, val pos: LatLng)

/** Spots at the same spot (often "area only" matches) fan out a little so each can be tapped. */
private fun spread(points: List<Pt>): List<Pt> {
    val groups = HashMap<String, Int>()
    return points.map { p ->
        val k = String.format(Locale.US, "%.4f,%.4f", p.pos.lat, p.pos.lng)
        val n = groups[k] ?: 0
        groups[k] = n + 1
        if (n == 0) p
        else {
            val angle = n * 2.4
            val r = 0.0004 * sqrt(n.toDouble())
            p.copy(pos = LatLng(p.pos.lat + r * cos(angle), p.pos.lng + r * sin(angle)))
        }
    }
}

@Composable
fun MapScreen(
    items: List<Item>,
    here: LatLng?,
    locStatus: LocStatus,
    onLocate: suspend () -> LatLng?,
    onOpen: (Item) -> Unit,
    pending: Int,
    onPlan: (List<String>) -> Unit,
    dark: Boolean,
) {
    val c = Wl.c
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var showDone by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }

    val shown = remember(items, showDone) { items.filter { it.done == showDone } }
    val points = remember(shown) { spread(shown.mapNotNull { i -> posOf(i)?.let { Pt(i, it) } }) }
    val noLocation = shown.count { geoQuery(it).isEmpty() }
    val notFound = shown.count {
        val q = geoQuery(it)
        q.isNotEmpty() && it.geo?.q == q && it.geo?.failed == true && !needsGeo(it)
    }
    val sel = points.firstOrNull { it.item.id == selected }?.item

    // ── the map view ────────────────────────────────────────────────────────
    val onMapTap by rememberUpdatedState { selected = null }
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            isTilesScaledToDpi = true
            isVerticalMapRepetitionEnabled = false
            setScrollableAreaLimitLatitude(MapView.getTileSystem().maxLatitude, MapView.getTileSystem().minLatitude, 0)
            controller.setZoom(4.0)
            controller.setCenter(GeoPoint(20.6, 78.9))
            overlays.add(
                MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                        onMapTap()
                        return true
                    }

                    override fun longPressHelper(p: GeoPoint?): Boolean = false
                }),
            )
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(obs)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // ── pins: diffed by spot id, bitmaps cached per look ────────────────────
    val markers = remember { HashMap<String, Marker>() }
    val bitmaps = remember { HashMap<PinKey, Bitmap>() }
    val px = density.density
    LaunchedEffect(points, selected, dark) {
        val keep = points.mapTo(HashSet()) { it.item.id }
        for (id in markers.keys.filter { it !in keep }) mapView.overlays.remove(markers.remove(id))
        for (p in points) {
            val id = p.item.id
            val key = PinKey(p.item.category, id == selected, p.item.done, p.item.geo?.approx == true, dark)
            val m = markers.getOrPut(id) {
                Marker(mapView).apply {
                    setInfoWindow(null)
                    setOnMarkerClickListener { _, _ ->
                        Haptics.tap()
                        selected = id
                        true
                    }
                    mapView.overlays.add(this)
                }
            }
            val pos = m.position
            if (pos == null || pos.latitude != p.pos.lat || pos.longitude != p.pos.lng) m.position = GeoPoint(p.pos.lat, p.pos.lng)
            m.title = p.item.title
            if (m.relatedObject != key) {
                val bmp = bitmaps.getOrPut(key) { pinBitmap(key, c, px) }
                m.icon = BitmapDrawable(context.resources, bmp)
                m.setAnchor(0.5f, pinAnchorY(key.selected))
                m.relatedObject = key
            }
        }
        // The selected pin draws on top.
        selected?.let { markers[it] }?.let {
            mapView.overlays.remove(it)
            mapView.overlays.add(it)
        }
        mapView.invalidate()
    }

    // ── frame all pins when the set of spots changes (not on every selection) ──
    val fitted = remember { arrayOf("") }
    LaunchedEffect(points, showDone, here) {
        val key = "$showDone|" + points.joinToString(",") { it.item.id }
        if (key == fitted[0]) return@LaunchedEffect
        fitted[0] = key
        val pts = points.map { GeoPoint(it.pos.lat, it.pos.lng) }
        val h = here
        mapView.whenLaidOut {
            when {
                pts.size == 1 -> {
                    mapView.controller.setZoom(14.0)
                    mapView.controller.setCenter(pts[0])
                }
                pts.isNotEmpty() -> {
                    val box = BoundingBox.fromGeoPointsSafe(pts)
                    mapView.zoomToBoundingBox(box, false, (60 * px).roundToInt(), 15.0, null)
                }
                h != null -> {
                    mapView.controller.setZoom(12.0)
                    mapView.controller.setCenter(GeoPoint(h.lat, h.lng))
                }
            }
        }
    }

    // ── you-are-here dot ────────────────────────────────────────────────────
    val meMarker = remember { arrayOfNulls<Marker>(1) }
    LaunchedEffect(here) {
        meMarker[0]?.let { mapView.overlays.remove(it) }
        meMarker[0] = here?.let { h ->
            Marker(mapView).apply {
                setInfoWindow(null)
                icon = BitmapDrawable(context.resources, meDotBitmap(px))
                setAnchor(0.5f, 0.5f)
                position = GeoPoint(h.lat, h.lng)
                setOnMarkerClickListener { _, _ -> false }
                // under the pins
                mapView.overlays.add(1.coerceAtMost(mapView.overlays.size), this)
            }
        }
        mapView.invalidate()
    }

    fun locate() {
        Haptics.tap()
        scope.launch {
            val p = here ?: onLocate()
            if (p != null) mapView.controller.animateTo(GeoPoint(p.lat, p.lng), max(mapView.zoomLevelDouble, 13.0), 800L)
        }
    }

    fun nearbyIds(): List<String> {
        val pool = items.filter { !it.done && posOf(it) != null }
        val center = sel?.let { posOf(it) } ?: here ?: return pool.take(5).map { it.id }
        return pool.sortedBy { distanceTo(it, center) ?: 0.0 }.take(4).map { it.id }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenH = maxHeight
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { mv ->
                val tiles = mv.overlayManager.tilesOverlay
                tiles.loadingBackgroundColor = c.paper.toArgb()
                tiles.loadingLineColor = c.paper.toArgb()
                tiles.setColorFilter(if (dark) DarkTiles else null)
                mv.setBackgroundColor(c.paper.toArgb())
                mv.invalidate()
            },
        )

        // attribution
        T(
            buildAnnotatedString {
                append("© ")
                withStyle(SpanStyle(color = c.ink2)) { append("OpenStreetMap") }
            },
            sans(9.5f, lineHeight = 1.4f),
            Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(bottom = 88.dp)
                .background(c.glassStrong, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                .tapArea { openUrl(context, "https://www.openstreetmap.org/copyright") }
                .padding(horizontal = 5.dp, vertical = 1.dp),
            color = c.ink3,
        )

        // top bar
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 24.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                ShowToggle(showDone) {
                    Haptics.tap()
                    showDone = it
                    selected = null
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(44.dp)
                        .press(scale = 0.9f, onClick = ::locate)
                        .glass(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (locStatus == LocStatus.asking) Spinner(c.ink2, size = 20.dp)
                    else Icon(Lucide.LocateFixed, if (here != null) c.blue500 else c.ink2, size = 20.dp)
                }
            }

            val off = noLocation + notFound
            if (pending > 0 || off > 0 || locStatus == LocStatus.denied) {
                FlowRow(
                    Modifier.padding(top = 8.dp).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (pending > 0) Chip {
                        Spinner(c.ink2, size = 14.dp)
                        T("Finding $pending spot${if (pending == 1) "" else "s"} on the map…", sans(12f, W.Semibold), color = c.ink2)
                    }
                    if (off > 0) Chip {
                        Icon(Lucide.MapPinOff, c.ink2, size = 14.dp)
                        T("$off not on the map${if (noLocation > 0) " · add a location to show them" else ""}", sans(12f, W.Semibold), color = c.ink2)
                    }
                    if (locStatus == LocStatus.denied) Chip {
                        T("Location is off — allow it in your phone settings", sans(12f, W.Semibold), color = c.ink2)
                    }
                }
            }
        }

        // empty
        if (points.isEmpty() && pending == 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = screenH / 3)
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    Modifier.glass(RoundedCornerShape(24.dp)).padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CatArt(Art.map, 44.dp)
                    T(
                        when {
                            shown.isNotEmpty() -> "No spots on the map yet"
                            !showDone -> "Your list is empty"
                            else -> "Nothing explored yet"
                        },
                        sans(15f, W.Bold).copy(textAlign = TextAlign.Center),
                        Modifier.padding(top = 8.dp),
                    )
                    T(
                        if (shown.isNotEmpty()) "Add an area or address to your spots and they’ll show up here."
                        else "Add spots with a location to see them here.",
                        sans(13f).copy(textAlign = TextAlign.Center),
                        Modifier.padding(top = 2.dp).widthIn(max = 240.dp),
                        color = c.ink2,
                    )
                }
            }
        }

        // selected spot
        val slide = with(density) { 30.dp.roundToPx() }
        AnimatedContent(
            targetState = sel,
            contentKey = { it?.id },
            transitionSpec = {
                (fadeIn(framerSpring(420f, 34f)) + slideInVertically(framerSpring<IntOffset>(420f, 34f)) { slide }) togetherWith
                    (fadeOut(tween(150)) + slideOutVertically(tween(150)) { slide }) using SizeTransform(clip = false)
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(start = 16.dp, end = 16.dp, bottom = 96.dp),
            label = "selected",
        ) { s ->
            if (s != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .glass(RoundedCornerShape(24.dp))
                        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                        .padding(16.dp),
                ) {
                    SelectedCard(
                        item = s,
                        distance = distanceTo(s, here),
                        onClose = { selected = null },
                        onOpen = { onOpen(s) },
                        onPlan = { onPlan((listOf(s.id) + nearbyIds().filter { it != s.id }).take(4)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Chip(content: @Composable () -> Unit) {
    Row(
        Modifier.glass(CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

/** To go / Been there with an ink pill that slides between the two. */
@Composable
private fun ShowToggle(done: Boolean, onChange: (Boolean) -> Unit) {
    val c = Wl.c
    val density = LocalDensity.current
    val xs = remember { mutableStateListOf(0, 0) }
    val ws = remember { mutableStateListOf(0, 0) }
    var h by remember { mutableIntStateOf(0) }
    val i = if (done) 1 else 0
    val x by animateDpAsState(with(density) { xs[i].toDp() }, framerSpring(500f, 38f), label = "segx")
    val w by animateDpAsState(with(density) { ws[i].toDp() }, framerSpring(500f, 38f), label = "segw")
    Box(Modifier.glass(CircleShape).padding(4.dp)) {
        if (ws[i] > 0) Box(Modifier.offset(x = x).size(w, with(density) { h.toDp() }).inkFill(CircleShape))
        Row {
            listOf("To go", "Been there").forEachIndexed { k, label ->
                val active = k == i
                val col by animateColorAsState(if (active) c.paper else c.ink2, tween(150), label = "segc")
                Box(
                    Modifier
                        .onPlaced {
                            xs[k] = it.positionInParent().x.roundToInt()
                            ws[k] = it.size.width
                            h = it.size.height
                        }
                        .tapArea { onChange(k == 1) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) { T(label, sans(13.5f, W.Bold), color = col) }
            }
        }
    }
}

@Composable
private fun SelectedCard(item: Item, distance: Double?, onClose: () -> Unit, onOpen: () -> Unit, onPlan: () -> Unit) {
    val c = Wl.c
    val context = LocalContext.current
    val cat = catOf(item.category)
    val price = priceTag(item.info)
    val warn = weekendWarning(item)
    val meta = listOfNotNull(
        distance?.let { "${formatKm(it)} away" },
        price,
        if (item.geo?.approx == true) "area only" else null,
    ).joinToString(" · ")
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp).background(c.tint(item.category), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            CatArt(item.category, 30.dp)
        }
        Column(Modifier.weight(1f).tapArea(onClick = onOpen)) {
            T(cat.label.uppercase(), sans(11f, W.Bold, tracking = 0.08f), color = c.catInk(item.category))
            T1(item.title, sans(17f, W.Bold, tracking = TIGHT))
            T1(meta.ifEmpty { item.location ?: "" }, sans(12.5f), color = c.ink2)
            if (warn != null && !item.done) T(warn, sans(12f, W.Semibold), Modifier.padding(top = 2.dp), color = c.amberChipText)
        }
        Box(
            Modifier.size(32.dp).background(c.paper2, CircleShape).tapArea(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.X, c.ink3, size = 16.dp) }
    }
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val shape = RoundedCornerShape(12.dp)
        Row(
            Modifier
                .weight(1f)
                .height(40.dp)
                .inkFill(shape)
                .tapArea {
                    Haptics.tap()
                    openUrl(context, mapsUrl(item))
                },
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.Navigation, c.paper, size = 14.dp, strokeWidth = 2.6f)
            T("Go", sans(13f, W.Bold), color = c.paper)
        }
        Box(
            Modifier
                .weight(1f)
                .height(40.dp)
                .background(c.accent.copy(alpha = 0.1f), shape)
                .tapArea {
                    Haptics.tap()
                    onOpen()
                },
            contentAlignment = Alignment.Center,
        ) { T("Details", sans(13f, W.Bold), color = c.accentInk) }
        if (!item.done) {
            Row(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .background(c.paper2, shape)
                    .tapArea {
                        Haptics.tap()
                        onPlan()
                    },
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Sparkles, c.ink2, size = 14.dp)
                T("Plan around", sans(13f, W.Bold), color = c.ink2)
            }
        }
    }
}

// ── map helpers ─────────────────────────────────────────────────────────────

private fun MapView.whenLaidOut(block: () -> Unit) {
    if (width > 0 && height > 0) block() else addOnFirstLayoutListener { _, _, _, _, _ -> block() }
}

/** CSS `invert(1) hue-rotate(180deg) brightness(0.85) contrast(0.9) saturate(0.6)` as one matrix. */
private val DarkTiles: ColorMatrixColorFilter by lazy {
    val m = ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))
    // hue-rotate(180deg): cos = -1, sin = 0
    val co = -1f
    val si = 0f
    m.postConcat(
        ColorMatrix(
            floatArrayOf(
                0.213f + co * 0.787f - si * 0.213f, 0.715f - co * 0.715f - si * 0.715f, 0.072f - co * 0.072f + si * 0.928f, 0f, 0f,
                0.213f - co * 0.213f + si * 0.143f, 0.715f + co * 0.285f + si * 0.140f, 0.072f - co * 0.072f - si * 0.283f, 0f, 0f,
                0.213f - co * 0.213f - si * 0.787f, 0.715f - co * 0.715f + si * 0.715f, 0.072f + co * 0.928f + si * 0.072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    val b = 0.85f
    m.postConcat(ColorMatrix(floatArrayOf(b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
    val k = 0.9f
    val t = (0.5f - 0.5f * k) * 255f
    m.postConcat(ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, t, 0f, k, 0f, 0f, t, 0f, 0f, k, 0f, t, 0f, 0f, 0f, 1f, 0f)))
    val s = 0.6f
    m.postConcat(
        ColorMatrix(
            floatArrayOf(
                0.213f + 0.787f * s, 0.715f - 0.715f * s, 0.072f - 0.072f * s, 0f, 0f,
                0.213f - 0.213f * s, 0.715f + 0.285f * s, 0.072f - 0.072f * s, 0f, 0f,
                0.213f - 0.213f * s, 0.715f - 0.715f * s, 0.072f + 0.928f * s, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    ColorMatrixColorFilter(m)
}

private data class PinKey(val cat: CategoryId, val selected: Boolean, val done: Boolean, val approx: Boolean, val dark: Boolean)

// Pin canvas (dp): the 40×48 pin box sits at (OX, OY); it scales from its bottom centre.
private const val PIN_W = 64f
private const val PIN_H = 80f
private const val OX = 12f
private const val OY = 18f
private const val PIVOT_X = OX + 20f
private const val PIVOT_Y = OY + 48f

/** Where the pin's tip (the web's iconAnchor [20, 46]) lands, as a fraction of the bitmap height. */
private fun pinAnchorY(selected: Boolean): Float {
    val s = if (selected) 1.22f else 1f
    return (PIVOT_Y - 2f * s) / PIN_H
}

/** The teardrop head: a 40×40 box, radius 50% 50% 50% 6px, rotated -45°, grown/shrunk by [outset]. */
private fun headPath(outset: Float): Path {
    val big = max(0f, 20f + outset)
    val small = max(0f, 6f + outset)
    val p = Path()
    p.addRoundRect(
        RectF(-20f - outset, -20f - outset, 20f + outset, 20f + outset),
        floatArrayOf(big, big, big, big, big, big, small, small),
        Path.Direction.CW,
    )
    val m = Matrix()
    m.postRotate(-45f)
    m.postTranslate(OX + 20f, OY + 20f)
    p.transform(m)
    return p
}

private fun android.graphics.Canvas.clipOut(path: Path) {
    if (Build.VERSION.SDK_INT >= 26) clipOutPath(path) else @Suppress("DEPRECATION") clipPath(path, Region.Op.DIFFERENCE)
}

private fun shadowLayer(canvas: android.graphics.Canvas, head: Path, inset: Float, blur: Float, dy: Float, alpha: Float) {
    canvas.save()
    canvas.clipOut(head)
    val p = headPath(-inset)
    p.offset(0f, dy)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb((alpha * 255).roundToInt(), 0, 0, 0)
        maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
    }
    canvas.drawPath(p, paint)
    canvas.restore()
}

private fun pinBitmap(key: PinKey, c: WlColors, density: Float): Bitmap {
    val bmp = Bitmap.createBitmap((PIN_W * density).roundToInt(), (PIN_H * density).roundToInt(), Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    cv.scale(density, density) // draw in dp
    val s = if (key.selected) 1.22f else 1f
    cv.scale(s, s, PIVOT_X, PIVOT_Y)

    if (key.done) {
        val layer = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.25f) })
            alpha = (0.85f * 255).roundToInt()
        }
        cv.saveLayer(null, layer)
    }

    val head = headPath(0f)
    // shadows (outside the head only, like CSS box-shadow)
    if (key.selected) {
        shadowLayer(cv, head, inset = 6f, blur = 16f, dy = 10f, alpha = 0.45f)
        cv.save()
        cv.clipOut(head)
        cv.drawPath(headPath(4f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(217, 255, 255, 255) })
        cv.restore()
    } else {
        shadowLayer(cv, head, inset = 4f, blur = 11f, dy = 6f, alpha = 0.35f)
    }

    // fill + border (inside the box)
    cv.drawPath(head, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.tint(key.cat).toArgb() })
    val bw = if (key.selected) 3.5f else 2.5f
    cv.drawPath(
        headPath(-bw / 2f),
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = bw
            color = c.catInk(key.cat).toArgb()
            if (key.approx) pathEffect = DashPathEffect(floatArrayOf(bw * 2.4f, bw * 1.6f), 0f)
        },
    )

    // the category art, upright in the middle of the head
    val artSize = 26f
    cv.save()
    cv.translate(OX + 20f - artSize / 2f, OY + 20f - artSize / 2f)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(cv), Size(artSize, artSize)) {
        drawArt(artOps(key.cat.art()))
    }
    cv.restore()

    if (key.done) cv.restore()
    return bmp
}

/** Leaflet circleMarker: radius 8, 3px white stroke, blue fill. */
private fun meDotBitmap(density: Float): Bitmap {
    val size = (24 * density).roundToInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    cv.scale(density, density)
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(50, 0, 0, 0)
        maskFilter = BlurMaskFilter(2f, BlurMaskFilter.Blur.NORMAL)
    }
    cv.drawCircle(12f, 12.5f, 9.5f, shadow)
    cv.drawCircle(12f, 12f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3B82F6.toInt() })
    cv.drawCircle(
        12f,
        12f,
        8f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = android.graphics.Color.WHITE
        },
    )
    return bmp
}
