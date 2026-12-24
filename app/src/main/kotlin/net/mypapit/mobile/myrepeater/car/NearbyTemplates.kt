package net.mypapit.mobile.myrepeater.car

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Header
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.ParkedOnlyOnClickListener
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.core.graphics.drawable.IconCompat
import net.mypapit.mobile.myrepeater.R
import net.mypapit.mobile.myrepeater.data.location.PresetLocation
import net.mypapit.mobile.myrepeater.ui.list.RepeaterListItem

/** Interactive map controls attached to [MapWithContentTemplate] via [MapController]. */
data class CarMapActions(
    val onZoomIn: () -> Unit,
    val onZoomOut: () -> Unit,
    val onRecenter: () -> Unit,
    val onPanModeChanged: (Boolean) -> Unit,
)

/**
 * Builds what the car is asked to show. Nearly every result is the same kind
 * of template, a map with content beside it, so moving between them never looks
 * like a new screen to the car. Only the location message and the list of
 * places take the whole screen.
 *
 * No text here may send the driver to the phone unless it says to look only
 * when safe (Google's car app quality rule VI-1).
 */
class NearbyTemplates(private val carContext: CarContext) {

    fun loading(mapActions: CarMapActions? = null): Template =
        withMap(ListTemplate.Builder().setHeader(header()).setLoading(true).build(), mapActions)

    /** The first download runs by itself, so the driver has nothing to do on the phone. */
    fun downloading(): Template = withMap(
        MessageTemplate.Builder(carContext.getString(R.string.car_downloading))
            .setHeader(header())
            .setLoading(true)
            .build(),
    )

    fun downloadFailed(onRetry: () -> Unit): Template =
        withMap(message(R.string.car_download_failed, action(R.string.car_retry, onRetry)))

    /**
     * Asking for a permission sends the driver to the phone, so the button
     * works only when parked and the message opens by saying to look only when
     * safe. It fills the screen instead of sitting beside the map, where the
     * narrow panel would cut it short. Choosing a place needs no phone at all.
     */
    fun needLocation(onAllow: () -> Unit, onChoosePlace: () -> Unit): Template {
        val allow = Action.Builder()
            .setTitle(carContext.getString(R.string.car_location_allow))
            .setOnClickListener(ParkedOnlyOnClickListener.create(onAllow))
            .build()
        return message(R.string.car_location_off, allow, action(R.string.car_choose_place, onChoosePlace))
    }

    /** Location is allowed but no position has come, for example under a roof. */
    fun noFix(onChoosePlace: () -> Unit): Template =
        withMap(message(R.string.car_location_waiting, action(R.string.car_choose_place, onChoosePlace)))

    fun noneInRange(onChoosePlace: () -> Unit, mapActions: CarMapActions? = null): Template =
        withMap(message(R.string.car_none_in_range, action(R.string.car_choose_place, onChoosePlace)), mapActions)

    /** Places to measure from; [onMyLocation] is null when the car is already using its own position. */
    fun places(places: List<PresetLocation>, onMyLocation: (() -> Unit)?, onPlace: (PresetLocation) -> Unit): Template {
        val list = ItemList.Builder()
        if (onMyLocation != null) {
            list.addItem(
                Row.Builder()
                    .setTitle(carContext.getString(R.string.car_my_location))
                    .setOnClickListener { onMyLocation() }
                    .build(),
            )
        }
        for (place in places) {
            list.addItem(Row.Builder().setTitle(CarPlaces.label(place)).setOnClickListener { onPlace(place) }.build())
        }
        val header = Header.Builder()
            .setTitle(carContext.getString(R.string.car_choose_place))
            .setStartHeaderAction(Action.BACK)
            .build()
        return ListTemplate.Builder().setHeader(header).setSingleList(list.build()).build()
    }

    fun list(
        items: List<RepeaterListItem>,
        focusedId: Long?,
        onFocus: (Long) -> Unit,
        mapActions: CarMapActions? = null,
        onChoosePlace: (() -> Unit)? = null,
    ): Template {
        val list = ItemList.Builder()
        for (item in items) {
            val focused = item.repeater.id == focusedId
            val icon = CarIcon.Builder(
                IconCompat.createWithResource(carContext, if (focused) R.drawable.ic_navigation else R.drawable.ic_car_pin),
            ).setTint(if (focused) CarColor.YELLOW else CarColor.DEFAULT).build()

            val row = Row.Builder()
                .setTitle(CarRowText.title(item.repeater))
                .setImage(icon, Row.IMAGE_TYPE_ICON)
                .setOnClickListener { onFocus(item.repeater.id) }
            tuning(item).takeIf { it.isNotEmpty() }?.let(row::addText)
            CarRowText.whereabouts(item).takeIf { it.isNotEmpty() }?.let(row::addText)
            list.addItem(row.build())
        }
        return withMap(ListTemplate.Builder().setHeader(header(onChoosePlace)).setSingleList(list.build()).build(), mapActions)
    }

    fun tuning(item: RepeaterListItem): String =
        CarRowText.tuning(item.repeater) { carContext.getString(R.string.car_tone, it) }

    private fun withMap(content: Template, mapActions: CarMapActions? = null): Template {
        val builder = MapWithContentTemplate.Builder().setContentTemplate(content)
        if (mapActions != null) {
            builder.setMapController(buildMapController(mapActions))
        }
        return builder.build()
    }

    /**
     * Four icon-only actions matching ACTIONS_CONSTRAINTS_MAP (max 4 actions, 0 custom titles).
     * Including [Action.PAN] is mandatory for Android Auto to dispatch surface pan/zoom callbacks.
     */
    private fun buildMapController(actions: CarMapActions): MapController {
        val mapActionStrip = ActionStrip.Builder()
            .addAction(Action.PAN)
            .addAction(mapIconAction(R.drawable.ic_car_zoom_in, actions.onZoomIn))
            .addAction(mapIconAction(R.drawable.ic_car_zoom_out, actions.onZoomOut))
            .addAction(mapIconAction(R.drawable.ic_car_recenter, actions.onRecenter))
            .build()
        return MapController.Builder()
            .setMapActionStrip(mapActionStrip)
            .setPanModeListener { inPanMode -> actions.onPanModeChanged(inPanMode) }
            .build()
    }

    private fun mapIconAction(@DrawableRes iconRes: Int, onClick: () -> Unit): Action =
        Action.Builder()
            .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, iconRes)).build())
            .setOnClickListener { onClick() }
            .build()

    private fun message(@StringRes text: Int, vararg actions: Action): Template =
        MessageTemplate.Builder(carContext.getString(text))
            .setHeader(header())
            .apply { actions.forEach(::addAction) }
            .build()

    private fun action(@StringRes title: Int, onClick: () -> Unit): Action =
        Action.Builder().setTitle(carContext.getString(title)).setOnClickListener { onClick() }.build()

    private fun header(onChoosePlace: (() -> Unit)? = null): Header = Header.Builder()
        .setTitle(carContext.getString(R.string.car_title))
        .setStartHeaderAction(Action.APP_ICON)
        .apply { if (onChoosePlace != null) addEndHeaderAction(mapIconAction(R.drawable.ic_car_pin, onChoosePlace)) }
        .build()
}
