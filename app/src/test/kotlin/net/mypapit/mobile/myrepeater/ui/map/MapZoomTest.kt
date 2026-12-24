package net.mypapit.mobile.myrepeater.ui.map

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

class MapZoomTest {

    /** Ground distance between the top and bottom edges, worked out from the Web Mercator projection itself. */
    private fun spanKm(zoom: Double, latitude: Double, heightDp: Double): Double {
        val worldDp = 512 * 2.0.pow(zoom)
        val centreY = ln(tan(PI / 4 + Math.toRadians(latitude) / 2))
        val half = heightDp / worldDp * PI
        fun latitudeAt(y: Double) = 2 * atan(exp(y)) - PI / 2
        return (latitudeAt(centreY + half) - latitudeAt(centreY - half)) * 40_075.016686 / (2 * PI)
    }

    @Test
    fun `the map spans 200 km from top to bottom on any screen height`() {
        for (latitude in listOf(1.5, 3.14, 6.9)) {
            for (heightDp in listOf(320.0, 640.0, 780.0, 1200.0)) {
                val zoom = MapZoom.forVerticalSpan(MapZoom.OPENING_SPAN_KM, latitude, heightDp)
                assertEquals(200.0, spanKm(zoom, latitude, heightDp), 0.5)
            }
        }
    }
}
