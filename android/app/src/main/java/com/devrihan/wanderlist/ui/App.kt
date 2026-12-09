package com.devrihan.wanderlist.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.devrihan.wanderlist.AppEvents
import com.devrihan.wanderlist.MainActivity
import com.devrihan.wanderlist.data.Ai
import com.devrihan.wanderlist.data.Auth
import com.devrihan.wanderlist.data.Decoy
import com.devrihan.wanderlist.data.Trips
import com.devrihan.wanderlist.data.Geocoder
import com.devrihan.wanderlist.data.Item
import com.devrihan.wanderlist.data.Prefs
import com.devrihan.wanderlist.data.Privacy
import com.devrihan.wanderlist.data.Profile
import com.devrihan.wanderlist.data.SpotStore
import com.devrihan.wanderlist.data.Store
import com.devrihan.wanderlist.data.Supa
import com.devrihan.wanderlist.data.rememberMyLocation
import com.devrihan.wanderlist.logic.DEFAULT_FILTERS
import com.devrihan.wanderlist.logic.Filters
import com.devrihan.wanderlist.logic.ListTab
import com.devrihan.wanderlist.logic.Sort
import com.devrihan.wanderlist.logic.applyFilters
import com.devrihan.wanderlist.logic.distanceTo
import com.devrihan.wanderlist.logic.listsOf
import com.devrihan.wanderlist.notify.Notify
import com.devrihan.wanderlist.ui.screens.DiscoverScreen
import com.devrihan.wanderlist.ui.screens.ListScreen
import com.devrihan.wanderlist.ui.sheets.RecPreview
import com.devrihan.wanderlist.data.AiException
import com.devrihan.wanderlist.data.Discover
import com.devrihan.wanderlist.data.Rec
import com.devrihan.wanderlist.ui.screens.MapScreen
import com.devrihan.wanderlist.ui.screens.Onboarding
import com.devrihan.wanderlist.ui.screens.SignInScreen
import com.devrihan.wanderlist.ui.screens.WeekendScreen
import com.devrihan.wanderlist.ui.sheets.BuddiesSheet
import com.devrihan.wanderlist.ui.sheets.FilterSheet
import com.devrihan.wanderlist.ui.sheets.ItemSheet
import com.devrihan.wanderlist.ui.sheets.ListSheet
import com.devrihan.wanderlist.ui.sheets.PlanSheet
import com.devrihan.wanderlist.ui.sheets.TripSheet
import com.devrihan.wanderlist.ui.sheets.SettingsSheet
import com.devrihan.wanderlist.ui.sheets.SpotSheet
import com.devrihan.wanderlist.ui.theme.W
import com.devrihan.wanderlist.ui.theme.WanderlistTheme
import com.devrihan.wanderlist.ui.theme.Wl
import com.devrihan.wanderlist.ui.theme.sans
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val THEME_KEY = "theme"

@Composable
fun WanderlistRoot(activity: MainActivity) {
    var themePref by remember {
        mutableStateOf(Prefs.getString(THEME_KEY)?.let { runCatching { ThemePref.valueOf(it) }.getOrNull() } ?: ThemePref.light)
    }
    val system = isSystemInDarkTheme()
    val dark = themePref == ThemePref.dark || (themePref == ThemePref.system && system)
    LaunchedEffect(dark) { activity.applySystemBars(dark) }
    val setTheme: (ThemePref) -> Unit = remember {
        { p ->
            themePref = p
            Prefs.putString(THEME_KEY, p.name)
        }
    }

    WanderlistTheme(dark) {
        Box(Modifier.fillMaxSize().background(Wl.c.paper).ambient(Wl.c)) {
            if (!Supa.isConfigured) {
                SignInScreen(configured = false, onSignIn = {})
                return@Box
            }
            val status by Auth.status.collectAsState(SessionStatus.Initializing)
            LaunchedEffect(Unit) { Auth.restoreLegacySession() }
            val user = (status as? SessionStatus.Authenticated)?.session?.user
            val key = when {
                status is SessionStatus.Initializing -> "splash"
                user == null -> "signin"
                else -> user.id
            }
            AnimatedContent(
                targetState = key,
                transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(250)) },
                label = "root",
            ) { k ->
                when (k) {
                    "splash" -> Splash()
                    "signin" -> SignInScreen(configured = true, onSignIn = { Auth.signInWithGoogle(activity) })
                    else -> {
                        val u = user ?: Auth.currentUser()
                        if (u == null) Splash() else Main(u, activity, themePref, setTheme, dark)
                    }
                }
            }
        }
    }
}

@Composable
fun Splash() {
    val c = Wl.c
    val t = rememberInfiniteTransition(label = "splash")
    val r by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "r")
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(40.dp).graphicsLayer { rotationZ = r }) {
            val w = 3.dp.toPx()
            drawCircle(c.accent.copy(alpha = 0.25f), radius = size.minDimension / 2 - w / 2, style = Stroke(w))
            drawArc(c.accent, -135f, 90f, false, topLeft = Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Butt))
        }
    }
}

private enum class SheetId { item, spot, rec, settings, filters, buddies, plan, list, trip }
private enum class PinState { set, setOn, unlock }

@Composable
private fun Main(user: UserInfo, activity: MainActivity, themePref: ThemePref, onTheme: (ThemePref) -> Unit, dark: Boolean) {
    val c = Wl.c
    val scope = rememberCoroutineScope()

    // ── toast ──
    var toast by remember { mutableStateOf<ToastData?>(null) }
    LaunchedEffect(toast?.id) {
        val t = toast ?: return@LaunchedEffect
        delay(if (t.action != null) 4500 else 2600)
        if (toast?.id == t.id) toast = null
    }
    val showToast: (String, String?, (() -> Unit)?) -> Unit = remember {
        { msg, label, run -> toast = ToastData(System.currentTimeMillis(), msg, label, run) }
    }
    val say: (String) -> Unit = remember { { msg -> showToast(msg, null, null) } }

    val privacy = remember { Privacy() }
    val priv = privacy.on
    val real = remember(user.id) { Store(user.id, user.email ?: "", scope, say) }
    DisposableEffect(real) {
        val job = real.start()
        onDispose { job.cancel() }
    }
    LaunchedEffect(priv) { real.paused = priv }
    val decoy = remember(user.id) { Decoy(user.id) { real.now } }
    val s: SpotStore = if (priv) decoy else real
    // Saved trip plans, shared with buddies; private mode keeps its own, in memory only.
    val trips = remember(user.id, priv) { Trips(if (priv) null else user.id, scope, say) }
    DisposableEffect(trips) { onDispose { trips.close() } }
    // A new or removed buddy changes whose plans we can see.
    val buddyKey = real.buddies.joinToString(",") { it.profile.id }
    LaunchedEffect(trips, buddyKey) { trips.refresh() }
    val visibleTrips = trips.list.filter { priv || it.owner == null || it.owner == user.id || real.buddies.any { b -> b.profile.id == it.owner } }

    var pin by remember { mutableStateOf<PinState?>(null) }
    var tab by remember { mutableStateOf(Tab.list) }
    var prevTab by remember { mutableStateOf(Tab.list) }
    var sheet by remember { mutableStateOf<SheetId?>(null) }
    var planIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var tripId by remember { mutableStateOf<String?>(null) }
    var tripOpens by remember { mutableIntStateOf(0) }
    var editingList by remember { mutableStateOf<String?>(null) }
    var spotId by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var listTab by remember { mutableStateOf(ListTab.todo) }
    var filters by remember { mutableStateOf(DEFAULT_FILTERS) }
    var permission by remember { mutableStateOf(Notify.permissionState(activity)) }
    val loc = rememberMyLocation()
    val listState = rememberLazyListState()
    val weekendScroll = rememberScrollState()
    val discoverState = rememberLazyListState()
    var recShown by remember { mutableStateOf<Rec?>(null) }
    var discovering by remember { mutableStateOf(false) }

    val sRef by rememberUpdatedState(s)

    // Geocode spots in the background so they show up on the map.
    val geocoder = remember(user.id) { Geocoder({ sRef.items }) { id, g -> sRef.setGeo(id, g) } }
    val geoKey = s.items.joinToString(",") { it.id + "|" + (it.location ?: "") + "|" + it.title + "|" + (it.geo != null) }
    LaunchedEffect(geoKey, real.loaded) { geocoder.run(real.loaded) }

    val refreshPermission: () -> Unit = { permission = Notify.permissionState(activity) }

    // Resume: permission may have changed in system settings; data may be stale.
    val resumed by AppEvents.resumed.collectAsState()
    LaunchedEffect(resumed) {
        refreshPermission()
        real.softRefresh()
    }
    // Notification tap → weekend tab.
    val openWeekend by AppEvents.openWeekend.collectAsState()
    LaunchedEffect(openWeekend) {
        if (openWeekend == null) return@LaunchedEffect
        sheet = null
        tab = Tab.weekend
        AppEvents.openWeekend.value = null
    }

    // Notification permission request (Android 13+).
    var permWaiter by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        Notify.markAsked()
        permWaiter?.complete(Unit)
        permWaiter = null
    }
    val requestPermission: () -> Unit = {
        scope.launch {
            if (Build.VERSION.SDK_INT >= 33 && Notify.permissionState(activity) == "prompt") {
                val d = CompletableDeferred<Unit>()
                permWaiter = d
                permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                d.await()
            } else if (Notify.permissionState(activity) == "denied") {
                // Already refused: the only way back is the app's notification settings.
                runCatching {
                    activity.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, activity.packageName),
                    )
                }
            }
            refreshPermission()
            real.requestReschedule()
        }
    }

    // Look up the weekend picks' guides in the background, so closed days show up.
    val picksKey = s.picks.joinToString(",") { it.id }
    LaunchedEffect(tab, picksKey) {
        if (tab != Tab.weekend) return@LaunchedEffect
        for (it in sRef.picks) {
            if (it.info != null || Ai.infoInflight.containsKey(it.id)) continue
            try {
                sRef.setInfo(it.id, Ai.infoAsync(it, false).await())
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                break // assistant busy or offline: try again next time
            }
        }
    }

    var shared by remember { mutableStateOf<SharedText?>(null) }
    val openAdd: () -> Unit = remember {
        {
            shared = null
            editing = null
            sheet = SheetId.item
        }
    }
    // "Share → Wanderlist": open a new spot and fill it from the link.
    val incomingShare by AppEvents.shared.collectAsState()
    LaunchedEffect(incomingShare) {
        val t = incomingShare ?: return@LaunchedEffect
        AppEvents.shared.value = null
        pin = null
        tab = Tab.list
        editing = null
        shared = t
        sheet = SheetId.item
    }
    val openEdit: (Item) -> Unit = remember {
        { item ->
            shared = null
            editing = item
            sheet = SheetId.item
        }
    }
    val openSpot: (Item) -> Unit = remember {
        { item ->
            spotId = item.id
            sheet = SheetId.spot
        }
    }
    val openRec: (Rec) -> Unit = remember {
        { r ->
            recShown = r
            sheet = SheetId.rec
        }
    }
    val addRec: (Rec) -> Unit = remember {
        { r ->
            sRef.add(
                ItemDraft(
                    title = r.title,
                    category = r.category,
                    note = if (r.spot != null) "Try the ${r.name.lowercase()}" else r.tag,
                    location = r.location,
                ),
            )
            // Keep the guide already looked up for it.
            Discover.info(r.id)?.let { info ->
                sRef.items.firstOrNull { it.title == r.title && it.info == null }?.let { sRef.setInfo(it.id, info) }
            }
            showToast("Added “${r.title}” to your list", null, null)
        }
    }
    val refreshDiscover: (com.devrihan.wanderlist.data.RecGroup?) -> Unit = { g ->
        if (!discovering) scope.launch {
            discovering = true
            try {
                val n = Discover.refresh(g)
                say(
                    when {
                        n == 0 -> "Nothing new right now — your list is up to date"
                        n == 1 -> "Found 1 new spot ✨"
                        else -> "Found $n new spots ✨"
                    },
                )
            } catch (e: AiException) {
                say(e.message ?: "Couldn’t reach the assistant")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                say("Couldn’t reach the assistant")
            } finally {
                discovering = false
            }
        }
    }
    val openPlan: (List<String>) -> Unit = remember {
        { ids ->
            planIds = ids
            sheet = SheetId.plan
        }
    }
    val openTrip: (String?) -> Unit = remember {
        { id ->
            tripId = id
            tripOpens++
            sheet = SheetId.trip
        }
    }
    val openListEdit: (String) -> Unit = remember {
        { name ->
            editingList = name
            sheet = SheetId.list
        }
    }
    val locate: suspend () -> com.devrihan.wanderlist.data.LatLng? = {
        val p = loc.request()
        if (p == null) say("Couldn’t get your location — check it’s allowed for Wanderlist")
        p
    }
    val sheetFilters: (Filters) -> Unit = { f ->
        scope.launch {
            if (f.sort == Sort.nearest && loc.here == null && locate() == null) return@launch
            filters = f
        }
    }
    val changeListTab: (ListTab) -> Unit = remember {
        { t ->
            listTab = t
            filters = filters.copy(query = "", categories = emptyList())
        }
    }
    val remove: (String) -> Unit = remember {
        { id ->
            val item = sRef.items.firstOrNull { it.id == id }
            val undo = sRef.remove(id)
            sheet = null
            Haptics.thud()
            showToast("Removed “${item?.title ?: "item"}”", "Undo", undo)
        }
    }
    val toggleDone: (String) -> Unit = remember {
        { id ->
            val item = sRef.items.firstOrNull { it.id == id }
            sRef.toggleDone(id)
            if (item != null && !item.done) showToast("Nice! Moved to Been there ✨", "Undo") { sRef.toggleDone(id) }
        }
    }
    val respond: (String, Boolean) -> Unit = remember {
        { id, accept ->
            real.respond(id, accept)
            if (accept) say("You’re buddies now 🎉")
        }
    }

    val realBuddies by remember { derivedStateOf { real.buddies.map { it.profile } } }
    val buddyProfiles = if (priv) emptyList() else realBuddies

    // Switching in/out of private mode starts from a clean, neutral view.
    val resetView: () -> Unit = {
        sheet = null
        editing = null
        tab = Tab.list
        listTab = ListTab.todo
        filters = DEFAULT_FILTERS
        scope.launch { listState.scrollToItem(0) }
    }
    val enterPrivate: () -> Unit = {
        Haptics.thud()
        resetView()
        privacy.enable()
    }
    val unlock: suspend (String) -> Boolean = { code ->
        val ok = privacy.unlock(code)
        if (ok) {
            resetView()
            decoy.reset()
        }
        ok
    }
    val onHold: () -> Unit = {
        if (priv) pin = PinState.unlock
        else if (privacy.hasPin) enterPrivate()
        else pin = PinState.setOn
    }

    // Back: PIN pad → sheet → tab → leave the app (moves it to the background).
    BackHandler(enabled = pin == null && sheet == null) {
        if (tab != Tab.list) {
            prevTab = tab
            tab = Tab.list
        } else activity.moveTaskToBack(true)
    }

    if (!real.ready || (real.myProfile == null && !real.loaded)) {
        Splash()
        return
    }
    val meProfile = real.myProfile
    if (meProfile == null) {
        Offline(onRetry = { real.retry() }, onSignOut = { scope.launch { Auth.signOut(activity) } })
        return
    }
    if (meProfile.username.isNullOrEmpty()) {
        Onboarding(meProfile) { p ->
            real.updateProfile(p)
            say("Welcome, @${p.username} ✨")
        }
        return
    }
    val me: Profile = meProfile
    val profiles = if (priv) emptyMap() else real.profiles
    val items = s.items
    val spotItem = spotId?.let { id -> items.firstOrNull { it.id == id } }
    val allLists = remember(items) { listsOf(items).map { it.name } }
    // Which Discover spots are already on the list (by loose name match).
    val savedKeys = remember(items) { items.mapTo(HashSet()) { Discover.key(it.title) } }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = priv,
            transitionSpec = {
                (fadeIn(tween(300, easing = EaseIos)) + scaleIn(tween(300, easing = EaseIos), 0.985f)) togetherWith
                    (fadeOut(tween(150)) + scaleOut(tween(150), 0.985f))
            },
            label = "private",
            modifier = Modifier.fillMaxSize(),
        ) { _ ->
            // Swap tabs instantly, then ease the new one in from the side it's on.
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (fadeIn(tween(180, easing = EaseIos)) + androidx.compose.animation.slideInHorizontally(tween(180, easing = EaseIos)) { _ -> dir * 48 }) togetherWith
                        fadeOut(tween(0))
                },
                label = "tab",
                modifier = Modifier.fillMaxSize(),
            ) { t ->
                Box(Modifier.fillMaxSize().widthIn(max = 512.dp), contentAlignment = Alignment.TopCenter) {
                    when (t) {
                        Tab.list -> ListScreen(
                            items = items, now = real.now, onOpen = openSpot, onToggle = toggleDone, onDelete = remove,
                            onAdd = openAdd, onSettings = { sheet = SheetId.settings }, tab = listTab, onTab = changeListTab,
                            filters = filters, onFilters = { filters = it }, onOpenFilters = { sheet = SheetId.filters },
                            me = me, profiles = profiles, buddies = buddyProfiles, incoming = if (priv) emptyList() else real.incoming,
                            onBuddies = { sheet = SheetId.buddies }, onRespond = respond, guest = priv, onHold = onHold,
                            holdMs = if (priv) 2000 else 1000, here = loc.here, locStatus = loc.status, onLocate = locate,
                            onEditList = openListEdit, onPlan = openPlan, state = listState,
                        )
                        Tab.discover -> DiscoverScreen(
                            savedKeys = savedKeys, now = real.now, refreshing = discovering, onRefresh = refreshDiscover,
                            onOpen = openRec, onAdd = addRec, state = discoverState,
                        )
                        Tab.map -> MapScreen(
                            items = items, here = loc.here, locStatus = loc.status, onLocate = locate, onOpen = openSpot,
                            pending = geocoder.pending, onPlan = openPlan, dark = dark,
                        )
                        Tab.weekend -> WeekendScreen(
                            picks = s.picks, pendingCount = s.pool.count { !it.done }, settings = s.settings, now = real.now,
                            permission = permission, onShuffle = { s.shuffle() }, onSwap = { s.swapOne(it) }, onDone = toggleDone,
                            onOpen = openSpot, onAdd = openAdd, onSettings = { sheet = SheetId.settings },
                            onEnableNotifications = requestPermission, me = me.id, profiles = profiles, onPlan = openPlan,
                            state = weekendScroll,
                            trips = visibleTrips,
                            onTrip = openTrip,
                        )
                    }
                }
            }
        }

        TabBar(
            tab = tab,
            onTab = { t ->
                if (t == tab) {
                    // Tapping the current tab scrolls back to the top.
                    scope.launch {
                        when (t) {
                            Tab.list -> listState.animateScrollToItem(0)
                            Tab.discover -> discoverState.animateScrollToItem(0)
                            Tab.weekend -> weekendScroll.animateScrollTo(0)
                            Tab.map -> Unit
                        }
                    }
                } else {
                    prevTab = tab
                    tab = t
                }
            },
            onAdd = openAdd,
            badge = if (tab == Tab.list) s.picks.size else 0,
        )
        Toast(toast) { toast = null }

        ItemSheet(
            open = sheet == SheetId.item,
            editing = editing,
            shared = shared,
            allLists = allLists,
            defaultList = filters.list,
            onClose = { sheet = null },
            onSave = { data ->
                val ed = editing
                if (ed != null) {
                    // Name/place/type changed → the cached guide is about something else now.
                    val stale = data.title != ed.title || (data.location ?: "") != (ed.location ?: "") || data.category != ed.category
                    s.update(ed.id, data, stale)
                    say("Saved")
                } else {
                    val first = s.items.isEmpty()
                    s.add(data)
                    say("Added “${data.title}”")
                    if (first && !priv && permission == "prompt") scope.launch {
                        delay(700)
                        requestPermission()
                    }
                }
                // Edits start from the spot view, so go back to it.
                sheet = if (ed != null) SheetId.spot else null
            },
            onDelete = remove,
            onToggleDone = { id ->
                toggleDone(id)
                sheet = null
            },
        )

        SpotSheet(
            item = if (sheet == SheetId.spot) spotItem else null,
            owner = spotItem?.owner?.takeIf { it != me.id }?.let { profiles[it] },
            onClose = { sheet = null },
            onEdit = openEdit,
            onToggleDone = toggleDone,
            onInfo = { id, info -> s.setInfo(id, info) },
            distance = spotItem?.let { distanceTo(it, loc.here) },
        )

        // A Discover recommendation: same guide, chat and directions, with "Add" instead of edit/done.
        val rec = recShown
        val recItem = rec?.let { it.asItem(Discover.info(it.id)) }
        SpotSheet(
            item = if (sheet == SheetId.rec) recItem else null,
            owner = null,
            onClose = { sheet = null },
            onEdit = {},
            onToggleDone = {},
            onInfo = { id, info -> Discover.setInfo(id, info) },
            distance = null,
            preview = rec?.let { r -> RecPreview(added = Discover.key(r.title) in savedKeys, onAdd = { addRec(r) }) },
        )

        PlanSheet(
            open = sheet == SheetId.plan,
            initial = planIds,
            items = items,
            here = loc.here,
            now = real.now,
            onClose = { sheet = null },
            onOpen = openSpot,
        )

        TripSheet(
            open = sheet == SheetId.trip,
            now = real.now,
            trip = trips[tripId],
            openKey = tripOpens,
            onClose = { sheet = null },
            onSave = { d ->
                s.add(d)
                say("Saved “${d.title}” to your list")
            },
            onKeep = { t ->
                val first = tripId == null
                trips.put(t)
                tripId = t.id
                if (first) say("Saved “${t.name}” to your plans")
            },
            onDelete = { t ->
                val undo = trips.remove(t.id)
                sheet = null
                showToast("Deleted “${t.name}”", "Undo", undo)
            },
        )

        val el = editingList
        ListSheet(
            name = if (sheet == SheetId.list) el else null,
            count = if (el != null) items.count { it.lists?.contains(el) == true } else 0,
            taken = allLists,
            onClose = { sheet = null },
            onRename = { from, to ->
                s.editList(from, to)
                if (filters.list == from) filters = filters.copy(list = to)
                say("Renamed to “$to”")
            },
            onDelete = { name ->
                s.editList(name, null)
                if (filters.list == name) filters = filters.copy(list = null)
                say("Deleted “$name”")
            },
        )

        FilterSheet(
            open = sheet == SheetId.filters,
            onClose = { sheet = null },
            filters = filters,
            onChange = sheetFilters,
            resultCount = applyFilters(items, filters, listTab, me.id, loc.here).size,
            people = listOf(me) + buddyProfiles,
            me = me.id,
        )

        SettingsSheet(
            open = sheet == SheetId.settings,
            onClose = { sheet = null },
            settings = s.settings,
            onChange = { next ->
                val was = s.settings.enabled
                s.changeSettings(next)
                if (!priv && next.enabled && !was && permission != "granted") requestPermission()
            },
            picks = s.picks,
            permission = permission,
            onTest = { Notify.sendTest(s.picks) },
            onRequestPermission = requestPermission,
            totalCount = items.size,
            doneCount = items.count { it.done },
            hasBuddies = buddyProfiles.isNotEmpty(),
            privacy = if (priv) null else PrivacyControls(
                hasPin = privacy.hasPin,
                onSetPin = { pin = PinState.set },
                onRemovePin = {
                    privacy.removePin()
                    say("PIN removed")
                },
            ),
            theme = themePref,
            onTheme = onTheme,
        )

        BuddiesSheet(
            open = sheet == SheetId.buddies && !priv,
            onClose = { sheet = null },
            me = me,
            buddies = real.buddies,
            incoming = real.incoming,
            outgoing = real.outgoing,
            onInvite = { real.sendInvite(it) },
            onRespond = respond,
            onRemove = { real.removeBuddy(it) },
            onSaveProfile = { real.updateProfile(it) },
            onSignOut = {
                sheet = null
                scope.launch { Auth.signOut(activity) }
            },
            toast = say,
        )

        PinPad(
            open = pin != null,
            mode = if (pin == PinState.unlock) PinMode.unlock else PinMode.set,
            onClose = { pin = null },
            onUnlock = unlock,
            onSet = { code ->
                if (pin == PinState.setOn) {
                    resetView()
                    privacy.setPin(code, true)
                } else {
                    privacy.setPin(code)
                    say("PIN saved 🔒")
                }
            },
        )
    }
}

@Composable
private fun Offline(onRetry: () -> Unit, onSignOut: () -> Unit) {
    val c = Wl.c
    Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CatArt(Art.offline, 56.dp)
            Spacer(Modifier.height(12.dp))
            T("Can't reach Wanderlist", sans(20f, W.Bold).copy(textAlign = TextAlign.Center))
            Spacer(Modifier.height(4.dp))
            T("Check your connection and try again.", sans(14f).copy(textAlign = TextAlign.Center), color = c.ink2)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.inkFill(CircleShape).tapArea(onClick = onRetry).padding(horizontal = 20.dp, vertical = 10.dp)) {
                    T("Retry", sans(14f, W.Bold), color = c.paper)
                }
                Box(Modifier.tapArea(onClick = onSignOut).padding(horizontal = 20.dp, vertical = 10.dp)) {
                    T("Sign out", sans(14f, W.Bold), color = c.ink3)
                }
            }
        }
    }
}
