package net.mypapit.mobile.myrepeater.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Template
import net.mypapit.mobile.myrepeater.data.location.PresetLocation

/** The few places offered on the car screen, one per region, so that one short list covers the country. */
object CarPlaces {
    /** As many rows as every car allows in a list. */
    const val MAX_ROWS = 6

    private val KEYS = listOf(
        "Kuala Lumpur|Kuala Lumpur City Centre",
        "Penang|Georgetown",
        "Johor|Johor Bahru",
        "Pahang|Kuantan (Bukit Pelindung)",
        "Sabah|Kota Kinabalu",
        "Sarawak|Kuching (Grand Margherita Hotel)",
    )

    /** At most [limit] places from [presets], leaving out the one with [currentKey]. */
    fun choose(presets: List<PresetLocation>, currentKey: String?, limit: Int = MAX_ROWS): List<PresetLocation> =
        KEYS.filter { it != currentKey }
            .mapNotNull { key -> presets.firstOrNull { it.key == key } }
            .take(limit.coerceAtLeast(0))

    /** The town alone, without the hill or hotel the position was taken from. */
    fun label(place: PresetLocation): String = place.name.substringBefore(" (")
}

/**
 * Lets the driver measure from a town instead of the car's own position, so
 * that the car app is usable without touching the phone. One tap, then back.
 */
class PlacesScreen(
    carContext: CarContext,
    private val presets: List<PresetLocation>,
    private val currentKey: String?,
    /** Called with the chosen place, or null for the car's own position. */
    private val onChosen: (PresetLocation?) -> Unit,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val canReset = currentKey != null
        val rows = try {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        } catch (e: Exception) {
            CarPlaces.MAX_ROWS
        }.coerceAtMost(CarPlaces.MAX_ROWS)
        return NearbyTemplates(carContext).places(
            places = CarPlaces.choose(presets, currentKey, if (canReset) rows - 1 else rows),
            onMyLocation = if (canReset) ({ choose(null) }) else null,
            onPlace = ::choose,
        )
    }

    private fun choose(place: PresetLocation?) {
        onChosen(place)
        screenManager.pop()
    }
}
