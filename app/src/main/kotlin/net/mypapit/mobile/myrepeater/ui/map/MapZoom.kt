package net.mypapit.mobile.myrepeater.ui.map

import kotlin.math.cos
import kotlin.math.log2

object MapZoom {
    /** How much ground the map shows from its top edge to its bottom edge when it opens on the user. */
    const val OPENING_SPAN_KM = 200.0

    private const val EQUATOR_KM = 40_075.016686

    /** MapLibre draws the whole world 512 dp wide at zoom 0, doubling at each level. */
    private const val WORLD_DP = 512.0

    /** The zoom at which a map [heightDp] tall, centred on [latitude], spans [spanKm] top to bottom. */
    fun forVerticalSpan(spanKm: Double, latitude: Double, heightDp: Double): Double =
        log2(EQUATOR_KM * cos(Math.toRadians(latitude)) * heightDp / (WORLD_DP * spanKm))
}
