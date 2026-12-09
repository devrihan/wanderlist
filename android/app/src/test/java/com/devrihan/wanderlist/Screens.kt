package com.devrihan.wanderlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.devrihan.wanderlist.data.*
import com.devrihan.wanderlist.logic.DEFAULT_FILTERS
import com.devrihan.wanderlist.logic.ListTab
import com.devrihan.wanderlist.ui.*
import com.devrihan.wanderlist.ui.screens.*
import com.devrihan.wanderlist.ui.sheets.*
import com.devrihan.wanderlist.ui.theme.WanderlistTheme
import com.devrihan.wanderlist.ui.theme.Wl
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xxhdpi")
class Screens {
    @get:Rule val rule = createComposeRule()

    private val now = System.currentTimeMillis()
    private val me = Profile("me", "a@b.c", "rihan", "Rihan", "notionists", "abc")
    private val items = listOf(
        Item("1", "Blue Tokai Coffee", CategoryId.cafe, note = "Try the cold brew", location = "Indiranagar, Bengaluru", createdAt = now, owner = "me",
            info = SpotInfo(summary = "Cosy roastery", price = "₹600 for two", hours = "8 am – 10 pm", priceLevel = 2)),
        Item("2", "Nandi Hills sunrise", CategoryId.nature, location = "Chikkaballapur", createdAt = now - 1000, owner = "me", lists = listOf("Weekend trips")),
        Item("3", "Toit Brewpub", CategoryId.food, location = "Indiranagar", createdAt = now - 2000, owner = "me"),
        Item("4", "Bangalore Palace", CategoryId.place, createdAt = now - 3000, owner = "me"),
        Item("5", "Go-karting at Grips", CategoryId.activity, createdAt = now - 4000, owner = "me", done = true, doneAt = now),
    )

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        rule.setContent {
            WanderlistTheme(dark) {
                Box(Modifier.fillMaxSize().background(Wl.c.paper).ambient(Wl.c)) { content() }
            }
        }
        rule.mainClock.advanceTimeBy(3000)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Composable private fun list() = ListScreen(
        items, now, {}, {}, {}, {}, {}, ListTab.todo, {}, DEFAULT_FILTERS, {}, {}, me, mapOf("me" to me), emptyList(), emptyList(),
        {}, { _, _ -> }, false, {}, 1000, null, LocStatus.idle, { null }, {}, {}, rememberLazyListState(),
    )

    @Test fun list_light() = shot("list_light") { list(); TabBarHost() }
    @Test fun list_dark() = shot("list_dark", dark = true) { list(); TabBarHost() }

    @Composable private fun TabBarHost() = Box(Modifier.fillMaxSize()) { TabBar(Tab.list, {}, {}, 3) }

    @Test fun weekend() = shot("weekend") {
        WeekendScreen(items.take(3), 4, DEFAULT_SETTINGS, now, "granted", {}, { true }, {}, {}, {}, {}, {}, "me", mapOf("me" to me), {}, rememberScrollState())
    }

    @Test fun signin() = shot("signin") { SignInScreen(true) {} }

    @Test fun settings() = shot("settings") {
        list()
        SettingsSheet(true, {}, DEFAULT_SETTINGS, {}, items.take(3), "granted", { true }, {}, 5, 1, false, PrivacyControls(false, {}, {}), ThemePref.light, {})
    }

    @Test fun item_sheet() = shot("item_sheet") {
        list()
        ItemSheet(true, null, null, listOf("Weekend trips"), null, {}, {}, {}, {})
    }

    @Test fun spot_sheet() = shot("spot_sheet") {
        list()
        SpotSheet(items[0], null, {}, {}, {}, { _, _ -> }, 2.4)
    }

    @Test fun trip_form() = shot("trip_form") {
        TripSheet(true, now, null, 1, {}, {}, {}, {})
    }

    private val trip = TripPlan(
        title = "Royal Mysuru on a shoestring", summary = "Palaces, filter coffee and a sunset on Chamundi Hills.",
        people = 2, budget = 5000, travel = 1000, hotel = 1500, buffer = 500, planBudget = 2000, spent = 1840, km = 14,
        split = mapOf("food" to 1080, "fun" to 520, "local" to 240),
        days = listOf(
            TripDay("Sat 13 Dec", "Palaces & coffee", listOf(
                TripStop("8:30 AM", "Hotel RRR", "food", "Gandhi Square, Mysuru 570001", 360, 0.0, null, "1 h", "Ghee masala dosa and filter coffee.", 12.3086, 76.6526),
                TripStop("10:00 AM", "Mysore Palace", "sight", "Sayyaji Rao Rd, Agrahara, Mysuru 570001", 240, 0.8, "walk 10 min", "2 h", "Go back at 7 PM on Sunday for the lights.", 12.3052, 76.6552),
                TripStop("1:00 PM", "Depth n Green", "cafe", "Jayalakshmipuram, Mysuru", 300, 4.0, "15 min auto", "1 h", ""),
                TripStop("4:30 PM", "Chamundi Hills", "sight", "Chamundi Hill Rd, Mysuru", 0, 9.2, "25 min auto", "2 h", "Sunset from the Nandi statue viewpoint."),
            )),
        ),
        tips = listOf("Carry cash for autos.", "Palace is shut to cameras inside."),
    )
    private val tripReq = TripRequest("Mysuru", "Bengaluru", listOf("Sat 13 Dec", "Sun 14 Dec"), 2, 5000, 1000, 1500)

    @Config(qualifiers = "w400dp-h2100dp-xxhdpi")
    @Test fun trip_plan() = shot("trip_plan") {
        Column(Modifier.padding(20.dp)) { TripView(trip, tripReq, false, null, {}, {}, {}) }
    }

    @Config(qualifiers = "w400dp-h2100dp-xxhdpi")
    @Test fun trip_plan_dark() = shot("trip_plan_dark", dark = true) {
        Column(Modifier.padding(20.dp)) { TripView(trip.copy(budget = null, buffer = 0, planBudget = null, estimate = 4400), tripReq, false, null, {}, {}, {}) }
    }

    @Config(qualifiers = "w400dp-h2400dp-xxhdpi")
    @Test fun discover() {
        Prefs.init(org.robolectric.RuntimeEnvironment.getApplication())
        shot("discover") {
            DiscoverScreen(setOf(Discover.key("Toit")), now, false, {}, {}, {}, rememberLazyListState())
            Box(Modifier.fillMaxSize()) { TabBar(Tab.discover, {}, {}, 0) }
        }
    }

    @Test fun discover_sheet() {
        Prefs.init(org.robolectric.RuntimeEnvironment.getApplication())
        val rec = Discover.all.first { it.group == RecGroup.dishes }
        shot("discover_sheet") {
            SpotSheet(rec.asItem(null), null, {}, {}, {}, { _, _ -> }, null, RecPreview(false) {})
        }
    }

    @Config(qualifiers = "w400dp-h2400dp-xxhdpi")
    @Test fun weekend_saved() = shot("weekend_saved") {
        WeekendScreen(
            items.take(1), 4, DEFAULT_SETTINGS, now, "granted", {}, { true }, {}, {}, {}, {}, {}, "me", mapOf("me" to me, "bud" to Profile("bud", "b@c.d", "asha", "Asha R")), {}, rememberScrollState(),
            trips = listOf(SavedTrip(name = "Mysuru plan", start = now, req = tripReq, plan = trip, owner = "me"), SavedTrip(name = "Coorg monsoon weekend", start = now, req = tripReq.copy(to = "Coorg", people = 4), plan = trip, owner = "bud")),
        )
    }
}
