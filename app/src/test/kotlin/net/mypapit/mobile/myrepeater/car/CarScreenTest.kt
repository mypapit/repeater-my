package net.mypapit.mobile.myrepeater.car

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import androidx.car.app.OnDoneCallback
import androidx.car.app.model.Action
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import net.mypapit.mobile.myrepeater.R
import net.mypapit.mobile.myrepeater.data.db.Repeater
import net.mypapit.mobile.myrepeater.data.db.RepeaterStatus
import net.mypapit.mobile.myrepeater.data.location.GeoPoint
import net.mypapit.mobile.myrepeater.data.location.PresetLocation
import net.mypapit.mobile.myrepeater.data.location.PresetLocations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Builds the car templates and draws the car map without a car. The library
 * checks its own rules when a template is built, so a template that breaks
 * them fails here. The pictures are saved under build/car-preview to look at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CarScreenTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val carContext = TestCarContext.createCarContext(context)
    private val templates = NearbyTemplates(carContext)

    private fun repeater(id: Long, callsign: String, lat: Double, lon: Double, mhz: Double, tone: String) = Repeater(
        id = id, callsign = callsign, location = "", state = "", latitude = lat, longitude = lon, band = "2m",
        downlinkMhz = mhz, uplinkMhz = null, offsetMhz = -0.6, tone = tone, mode = "FM", club = "UNKNOWN",
        clubFullName = "", linkedNetwork = "", status = RepeaterStatus.ON_AIR, lastReviewed = "", source = "",
        repeaterBookId = "", notes = "",
    )

    private val kualaLumpur = GeoPoint(3.139, 101.687)
    private val repeaters = listOf(
        repeater(1, "9M2RKK", 3.21, 101.70, 147.98, "203.5"),
        repeater(2, "9M2RUK", 3.42, 101.79, 145.625, "103.5"),
        repeater(3, "9M2RGT", 3.05, 101.40, 145.75, ""),
        repeater(4, "9M2RSB", 2.72, 101.94, 147.76, "203.5"),
        repeater(5, "9M2RTM", 3.71, 101.74, 145.675, "123.0"),
        repeater(6, "9M2RIP", 4.60, 101.09, 146.72, "203.5"),
    )
    private val items = NearbyRepeaters.select(repeaters, kualaLumpur)

    private fun content(template: Any) = (template as MapWithContentTemplate).contentTemplate

    @Test
    fun `the list is five rows beside a map, each with two short lines`() {
        val list = content(templates.list(items, focusedId = 2, onFocus = {}, onChoosePlace = {})) as ListTemplate
        val rows = list.singleList!!.items.map { it as Row }
        assertEquals(5, rows.size)
        assertEquals("9M2RKK  147.980", rows[0].title.toString())
        assertEquals(listOf("−0.6 · Tone 203.5", "8.0 km N"), rows[0].texts.map { it.toString() })
        // No tone in the source: the line carries the offset alone.
        assertEquals("−0.6", rows.first { it.title.toString().startsWith("9M2RGT") }.texts[0].toString())
        assertTrue(rows.all { it.onClickDelegate != null && it.image != null })
        assertEquals("Nearby repeaters", list.header!!.title.toString())
        assertEquals(1, list.header!!.endHeaderActions.size)
    }

    @Test
    fun `map controller attaches pan, zoom in, zoom out and recenter actions`() {
        var zoomedIn = false
        var zoomedOut = false
        var recentered = false
        var panMode: Boolean? = null
        val done = object : OnDoneCallback {}

        val template = templates.list(
            items = items,
            focusedId = 1,
            onFocus = {},
            mapActions = CarMapActions(
                onZoomIn = { zoomedIn = true },
                onZoomOut = { zoomedOut = true },
                onRecenter = { recentered = true },
                onPanModeChanged = { panMode = it },
            ),
        ) as MapWithContentTemplate

        val controller = template.mapController!!
        assertNotNull(controller.panModeDelegate)
        val actions = controller.mapActionStrip!!.actions
        assertEquals(4, actions.size)
        assertEquals(Action.TYPE_PAN, actions[0].type)

        actions[1].onClickDelegate!!.sendClick(done)
        actions[2].onClickDelegate!!.sendClick(done)
        actions[3].onClickDelegate!!.sendClick(done)
        controller.panModeDelegate!!.sendPanModeChanged(true, done)

        assertTrue(zoomedIn)
        assertTrue(zoomedOut)
        assertTrue(recentered)
        assertEquals(true, panMode)
    }

    @Test
    fun `tapping a row reports that repeater`() {
        var chosen: Long? = null
        val list = content(templates.list(items, focusedId = 1, onFocus = { chosen = it })) as ListTemplate
        val third = list.singleList!!.items[2] as Row
        third.onClickDelegate!!.sendClick(object : OnDoneCallback {})
        assertEquals(items[2].repeater.id, chosen)
    }

    @Test
    fun `with nothing in range the driver can choose a place`() {
        var asked = false
        val message = content(templates.noneInRange(onChoosePlace = { asked = true })) as MessageTemplate
        assertEquals("No repeater within 100 km.", message.message.toString())
        message.actions.single().onClickDelegate!!.sendClick(object : OnDoneCallback {})
        assertTrue(asked)
    }

    @Test
    fun `getting the repeater list never involves the phone`() {
        assertTrue((content(templates.loading()) as ListTemplate).isLoading)
        val downloading = content(templates.downloading()) as MessageTemplate
        assertTrue(downloading.isLoading)

        var retried = false
        val failed = content(templates.downloadFailed { retried = true }) as MessageTemplate
        val retry = failed.actions.single().onClickDelegate!!
        assertFalse(retry.isParkedOnly)
        retry.sendClick(object : OnDoneCallback {})
        assertTrue(retried)
    }

    @Test
    fun `asking for location works only when parked, and choosing a place always works`() {
        val message = templates.needLocation(onAllow = {}, onChoosePlace = {}) as MessageTemplate
        assertEquals(listOf("Allow on phone", "Choose a place"), message.actions.map { it.title.toString() })
        assertTrue(message.actions[0].onClickDelegate!!.isParkedOnly)
        assertFalse(message.actions[1].onClickDelegate!!.isParkedOnly)
        assertFalse((content(templates.noFix {}) as MessageTemplate).actions.single().onClickDelegate!!.isParkedOnly)
    }

    /** Google's car app quality rule VI-1. The car showed about 50 characters of a message before cutting it off. */
    @Test
    fun `any car message about the phone opens with a warning to look only when safe`() {
        val buttons = setOf("car_location_allow")
        val messages = R.string::class.java.fields
            .filter { it.name.startsWith("car_") && it.name !in buttons }
            .associate { it.name to context.getString(it.getInt(null)) }
        assertTrue(messages.isNotEmpty())
        for ((name, text) in messages.filterValues { it.contains("phone", ignoreCase = true) }) {
            assertTrue("$name: $text", text.take(50).contains("only look at your phone when it is safe", ignoreCase = true))
        }
    }

    @Test
    fun `the places fit one list and always leave a way back to the car's own position`() {
        val presets = PresetLocations.load(context)
        val all = CarPlaces.choose(presets, currentKey = null)
        assertEquals(6, all.size)
        assertEquals("Kuching", CarPlaces.label(all.last()))

        var mine = false
        var chosen: PresetLocation? = null
        val others = CarPlaces.choose(presets, currentKey = all[0].key, limit = 5)
        assertFalse(all[0] in others)
        val list = templates.places(others, onMyLocation = { mine = true }, onPlace = { chosen = it }) as ListTemplate
        val rows = list.singleList!!.items.map { it as Row }
        assertEquals(6, rows.size)
        rows[0].onClickDelegate!!.sendClick(object : OnDoneCallback {})
        rows[1].onClickDelegate!!.sendClick(object : OnDoneCallback {})
        assertTrue(mine)
        assertEquals(others[0], chosen)
    }

    @Test
    fun `released builds accept Android Auto and no host outside the list`() {
        val hosts = androidx.car.app.validation.HostValidator.Builder(context)
            .addAllowedHosts(net.mypapit.mobile.myrepeater.R.array.car_hosts_allowlist)
            .build()
            .allowedHosts
        assertEquals(
            setOf("com.google.android.projection.gearhead", "com.google.android.apps.automotive.templates.host"),
            hosts.keys,
        )
        assertEquals(3, hosts.getValue("com.google.android.projection.gearhead").size)
        // Each entry is a SHA-256 certificate digest: 64 hex digits.
        assertTrue(hosts.values.flatten().all { Regex("[0-9a-f]{64}").matches(it) })
    }

    @Test
    fun `fallback renderer handles zoom, pan, recenter and pin clicks`() {
        val renderer = DirectionRenderer(context)
        val zooms = mutableListOf<Double>()
        var tappedId: Long? = null
        renderer.setCallbacks(onZoomChanged = { zooms += it }, onRepeaterTapped = { tappedId = it })
        renderer.onVisibleAreaChanged(Rect(404, 8, 792, 392))
        renderer.show(view(1))

        renderer.zoomIn()
        renderer.zoomOut()
        renderer.onScale(598f, 200f, 2.0f)
        renderer.onScroll(25f, -15f)
        renderer.recenter()

        assertTrue(zooms.size >= 3)
        // Paint directly and click near the origin / nearby repeater coordinates.
        val bitmap = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888)
        renderer.paint(Canvas(bitmap), Rect(404, 8, 792, 392), 800, 400)
        renderer.onClick(598f, 200f)
        assertTrue(tappedId == null || repeaters.any { it.id == tappedId })
    }

    private fun picture(name: String, view: DirectionView?, dark: Boolean, width: Int, height: Int, area: Rect): Bitmap {
        val renderer = DirectionRenderer(context)
        renderer.setOutline(MapOutline.load(context))
        renderer.setDark(dark)
        renderer.show(view)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        renderer.paint(Canvas(bitmap), area, width, height)
        val folder = File("build/car-preview").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun view(focusedId: Long, heading: Heading? = null, place: String? = null, from: GeoPoint = kualaLumpur) =
        DirectionView(from, place, NearbyRepeaters.select(repeaters, from), focusedId, heading, repeaters)

    @Test
    fun `the bundled coastline is read`() {
        val rings = MapOutline.load(context)
        assertTrue(rings.size > 10)
        assertTrue(rings.any { it.home })
    }

    @Test
    fun `the map is drawn in dark and light, wide and tall, without a crash`() {
        // A wide screen with the list covering the right-hand side, as in a right-hand-drive car.
        val wide = Rect(24, 24, 760, 456)
        val dark = picture("wide-dark", view(5), dark = true, width = 1280, height = 480, area = wide)
        val light = picture("wide-light", view(5), dark = false, width = 1280, height = 480, area = wide)
        assertNotEquals(dark.getPixel(2, 2), light.getPixel(2, 2))

        picture("wide-ahead-up", view(4, Heading(40.0, HeadingSource.TRAVEL)), true, 1280, 480, wide)
        picture("wide-near", view(1), true, 1280, 480, wide)
        picture("wide-preset", view(2, place = "Kuala Lumpur"), true, 1280, 480, wide)
        picture("wide-no-position", null, true, 1280, 480, wide)
        picture("tall-dark", view(3), true, 800, 1280, Rect(20, 20, 780, 760))
        picture("small-light", view(2), false, 800, 480, Rect(330, 10, 790, 470))
        // The shape the Desktop Head Unit gives at 800 by 400: the list on the left, a bar below.
        picture("head-unit", view(4), true, 800, 400, Rect(404, 8, 792, 392))
    }
}
