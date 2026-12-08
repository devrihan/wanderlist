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
        TripSheet(true, now, {}, {})
    }

    private val trip = TripPlan(
        title = "Royal Mysuru in two days", summary = "Palaces, filter coffee and a sunset on Chamundi Hills.",
        people = 2, budget = 5000, spent = 4720, km = 312,
        split = mapOf("travel" to 1400, "stay" to 1800, "food" to 1120, "fun" to 400),
        days = listOf(
            TripDay("Sat 13 Dec", "Palaces & coffee", listOf(
                TripStop("6:30 AM", "KSRTC Airavat to Mysuru", "travel", "Majestic → Mysuru", 700, 145.0, "3 h bus", null, "Book the 6:30 AM non-stop on the KSRTC app."),
                TripStop("10:00 AM", "Hotel RRR", "food", "Gandhi Square", 360, 1.2, "5 min auto", "1 h", "Ghee masala dosa and filter coffee."),
                TripStop("11:30 AM", "Mysore Palace", "sight", "Sayyaji Rao Rd", 240, 0.6, "walk 8 min", "2 h", "Go back at 7 PM on Sunday for the lights."),
                TripStop("4:00 PM", "Depth n Green", "cafe", "Jayalakshmipuram", 300, 4.0, "15 min auto", "1 h", ""),
                TripStop("9:30 PM", "Hotel Pai Vista", "stay", "Near bus stand", 1800, 3.5, "auto", null, "Book a double room ahead."),
            )),
        ),
        tips = listOf("Carry cash for autos.", "Palace is shut to cameras inside."),
    )
    private val tripReq = TripRequest("Mysuru", "Bengaluru", listOf("Sat 13 Dec", "Sun 14 Dec"), 2, 5000)

    @Config(qualifiers = "w400dp-h1900dp-xxhdpi")
    @Test fun trip_plan() = shot("trip_plan") {
        Column(Modifier.padding(20.dp)) { TripView(trip, tripReq, false, null, {}, {}, {}) }
    }

    @Config(qualifiers = "w400dp-h1900dp-xxhdpi")
    @Test fun trip_plan_dark() = shot("trip_plan_dark", dark = true) {
        Column(Modifier.padding(20.dp)) { TripView(trip.copy(budget = null, estimate = 5200), tripReq, false, null, {}, {}, {}) }
    }
}
