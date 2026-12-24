package net.mypapit.mobile.myrepeater.car

import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.CarSensors
import androidx.car.app.hardware.info.Compass
import androidx.car.app.model.Template
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch
import net.mypapit.mobile.myrepeater.AppContainer
import net.mypapit.mobile.myrepeater.data.db.Repeater
import net.mypapit.mobile.myrepeater.data.db.RepeaterStatus
import net.mypapit.mobile.myrepeater.data.location.GeoPoint
import net.mypapit.mobile.myrepeater.data.location.LocationFix
import net.mypapit.mobile.myrepeater.data.location.LocationSource
import net.mypapit.mobile.myrepeater.data.location.PresetLocation
import net.mypapit.mobile.myrepeater.data.settings.LocationMode
import net.mypapit.mobile.myrepeater.data.sync.SyncState
import net.mypapit.mobile.myrepeater.ui.list.RepeaterListItem

/** Where the car screen measures from, or why it cannot. */
private sealed interface Origin {
    /** Device location is chosen but not allowed, or no place has been picked. */
    data object Unavailable : Origin

    /** Allowed, and waiting for the first fix. */
    data object Waiting : Origin

    /** Allowed, but no fix has come for a while. */
    data object NoFix : Origin

    data class At(val fix: LocationFix, val placeName: String? = null) : Origin
}

private sealed interface CarState {
    data object Loading : CarState
    data object Downloading : CarState
    data object DownloadFailed : CarState
    data object NeedLocation : CarState
    data object NoFix : CarState
    data class Ready(val view: DirectionView) : CarState
}

/**
 * The main screen of the car app: the five nearest repeaters in a list, with an
 * interactive map and compact direction HUD beside it.
 *
 * Everything it needs can be done in the car. It downloads the repeater list
 * itself when there is none, and a driver who has not allowed location can pick
 * a town on [PlacesScreen]. Only the permission itself is given on the phone.
 *
 * Location is read only while this screen is showing, and is used on the
 * device to order the list and aim the arrow. Nothing is sent anywhere.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class NearbyScreen(
    carContext: CarContext,
    private val container: AppContainer,
    private val renderer: CarMapSurface,
) : Screen(carContext) {

    private val permission = MutableStateFlow(container.locationSource.hasPermission())
    private val focusRequest = MutableStateFlow(CarMemory.focusedRepeaterId)
    private val chosenPlace = MutableStateFlow(CarMemory.place)
    private val downloadFailed = MutableStateFlow(false)
    private var downloadJob: Job? = null
    private val handler = Handler(Looper.getMainLooper())
    private val templates = NearbyTemplates(carContext)
    private val mapActions = CarMapActions(
        onZoomIn = renderer::zoomIn,
        onZoomOut = renderer::zoomOut,
        onRecenter = renderer::recenter,
        onPanModeChanged = renderer::setPanMode,
    )

    private var state: CarState = CarState.Loading

    /** The order last worked out, and where the car was then. */
    private var ordered: List<RepeaterListItem> = emptyList()
    private var orderedAt: GeoPoint? = null
    private var orderedFrom: List<Repeater>? = null

    /** Row titles last sent to the car, or null if the last template sent was not a filled list. */
    private var sentTitles: List<String>? = null
    private var lastShown: Any? = null

    init {
        renderer.setCallbacks(
            onZoomChanged = { zoom ->
                lifecycleScope.launch { container.appSettings.setCarMapZoom(zoom) }
            },
            onRepeaterTapped = { id -> focusOn(id, fromMapTap = true) },
        )

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.appSettings.settings
                    .map { it.carMapZoom }
                    .distinctUntilChanged()
                    .collect(renderer::setPreferredZoom)
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                permission.value = container.locationSource.hasPermission()
                if (container.database.repeaterDao().count() == 0) download()
                states().collect(::show)
            }
        }
    }

    /** Fetches the public repeater list, the same download the phone app makes on its first start. */
    private fun download() {
        if (downloadJob?.isActive == true) return
        downloadFailed.value = false
        downloadJob = lifecycleScope.launch {
            container.syncPrefs.setLastAttempt(System.currentTimeMillis())
            container.syncRepository.sync().collect { if (it is SyncState.Failed) downloadFailed.value = true }
        }
    }

    private fun states(): Flow<CarState> {
        // Null once there are repeaters to show; the car needs nothing else from a download.
        val missingData: Flow<CarState?> = combine(
            container.database.repeaterDao().observeCount(),
            downloadFailed,
        ) { count, failed ->
            when {
                count > 0 -> null
                failed -> CarState.DownloadFailed
                else -> CarState.Downloading
            }
        }

        val phoneOrigin: Flow<Origin> = combine(container.appSettings.settings, permission) { settings, granted ->
            Triple(settings.locationMode, settings.presetKey, granted)
        }.distinctUntilChanged().flatMapLatest { (mode, presetKey, granted) ->
            when {
                mode == LocationMode.PRESET -> flowOf(
                    container.presets.firstOrNull { it.key == presetKey }
                        ?.let { Origin.At(LocationFix(it.point), it.name) }
                        ?: Origin.Unavailable,
                )
                granted -> channelFlow {
                    send(Origin.Waiting)
                    val giveUp = launch {
                        delay(FIX_WAIT_MS)
                        send(Origin.NoFix)
                    }
                    container.locationSource.fixes().collect {
                        giveUp.cancel()
                        send(Origin.At(it))
                    }
                }
                else -> flowOf(Origin.Unavailable)
            }
        }

        // A place chosen in the car comes before the phone app's own setting, which it leaves alone.
        val origin: Flow<Origin> = chosenPlace.flatMapLatest { place ->
            if (place == null) phoneOrigin else flowOf(Origin.At(LocationFix(place.point), CarPlaces.label(place)))
        }

        return combine(
            missingData,
            container.database.repeaterDao().observeAll(),
            origin,
            carCompass(),
            focusRequest,
        ) { missing, repeaters, where, compass, focus ->
            missing ?: when (where) {
                Origin.Unavailable -> CarState.NeedLocation
                Origin.Waiting -> CarState.Loading
                Origin.NoFix -> CarState.NoFix
                is Origin.At -> CarState.Ready(view(repeaters, where, compass, focus))
            }
        }
    }

    private fun view(repeaters: List<Repeater>, where: Origin.At, compass: Float?, focus: Long?): DirectionView {
        val point = where.fix.point
        if (orderedFrom !== repeaters || NearbyRepeaters.shouldReorder(orderedAt, point)) {
            ordered = NearbyRepeaters.select(repeaters, point, rowLimit())
            orderedAt = point
            orderedFrom = repeaters
        } else {
            ordered = NearbyRepeaters.remeasure(ordered, point)
        }
        val activeWithCoords = repeaters.filter { it.status != RepeaterStatus.OFF_AIR && it.hasCoordinates }
        return DirectionView(
            origin = point,
            placeName = where.placeName,
            items = ordered,
            focusedId = NearbyRepeaters.resolveFocus(focus, ordered, activeWithCoords),
            // A chosen place is not where the car is, so the car's heading says nothing about it.
            heading = if (where.placeName != null) null else Headings.pick(compass, where.fix.courseDeg, where.fix.speedMps),
            allRepeaters = activeWithCoords,
        )
    }

    /** How many rows this car allows, in case it is fewer than five. */
    private fun rowLimit(): Int = try {
        carContext.getCarService(ConstraintManager::class.java)
            .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
    } catch (e: Exception) {
        NearbyRepeaters.MAX_ROWS
    }

    /**
     * The vehicle's compass heading, at most once a second; null where the car
     * has none or does not share it. Not every car does.
     */
    private fun carCompass(): Flow<Float?> = callbackFlow<Float?> {
        trySend(null)
        val sensors = try {
            carContext.getCarService(CarHardwareManager::class.java).carSensors
        } catch (e: Exception) {
            null
        }
        val listener = OnCarDataAvailableListener<Compass> { data ->
            val orientations = data.orientations
            val azimuth = if (orientations.status == CarValue.STATUS_SUCCESS) orientations.value?.firstOrNull() else null
            trySend(azimuth?.let { Headings.step(it.toDouble()).toFloat() })
        }
        try {
            sensors?.addCompassListener(CarSensors.UPDATE_RATE_NORMAL, ContextCompat.getMainExecutor(carContext), listener)
        } catch (e: Exception) {
            // No permission or no sensor: carry on without a car compass.
        }
        awaitClose {
            try {
                sensors?.removeCompassListener(listener)
            } catch (e: Exception) {
                // Already gone with the car connection.
            }
        }
    }.distinctUntilChanged().sample(COMPASS_SAMPLE_MS)

    private fun show(next: CarState) {
        state = next
        renderer.show((next as? CarState.Ready)?.view)

        // The car is asked to redraw the list only when its words or selection have changed.
        val shown: Any = when (next) {
            is CarState.Ready -> next.view.items.map(::rowKey) to next.view.focusedId
            else -> next
        }
        if (shown != lastShown) {
            lastShown = shown
            invalidate()
        }
    }

    private fun rowKey(item: RepeaterListItem): List<String> =
        listOf(CarRowText.title(item.repeater), templates.tuning(item), CarRowText.whereabouts(item))

    override fun onGetTemplate(): Template = when (val current = state) {
        CarState.Loading -> loading(withMapControls = false)
        CarState.Downloading -> templates.downloading().also { sentTitles = null }
        CarState.DownloadFailed -> templates.downloadFailed(onRetry = ::download).also { sentTitles = null }
        CarState.NeedLocation -> templates.needLocation(
            onAllow = {
                carContext.requestPermissions(LocationSource.PERMISSIONS.toList()) { _, _ ->
                    permission.value = container.locationSource.hasPermission()
                }
            },
            onChoosePlace = ::choosePlace,
        ).also { sentTitles = null }
        CarState.NoFix -> templates.noFix(onChoosePlace = ::choosePlace).also { sentTitles = null }
        is CarState.Ready -> list(current.view)
    }

    private fun loading(withMapControls: Boolean): Template {
        sentTitles = null
        return templates.loading(if (withMapControls) mapActions else null)
    }

    private fun list(view: DirectionView): Template {
        if (view.items.isEmpty()) {
            sentTitles = null
            return templates.noneInRange(onChoosePlace = ::choosePlace, mapActions = mapActions)
        }
        val titles = view.items.map { CarRowText.title(it.repeater) }

        // The car counts a list with different row titles as a new step, and allows only five
        // steps. A list that follows a "loading" one is free, so a changed list is sent in two
        // parts: loading now, the new rows a moment later.
        val previous = sentTitles
        if (previous != null && previous != titles) {
            handler.post(::invalidate)
            return loading(withMapControls = true)
        }
        sentTitles = titles
        return templates.list(
            items = view.items,
            focusedId = view.focusedId,
            onFocus = { id -> focusOn(id, fromMapTap = false) },
            mapActions = mapActions,
            onChoosePlace = ::choosePlace,
        )
    }

    private fun choosePlace() {
        val screen = PlacesScreen(carContext, container.presets, chosenPlace.value?.key) { place ->
            CarMemory.place = place
            CarMemory.focusedRepeaterId = null
            focusRequest.value = null
            chosenPlace.value = place
            // Leave the old answer behind, and let the map follow to the new place.
            state = CarState.Loading
            lastShown = CarState.Loading
            renderer.recenter()
        }
        screenManager.push(screen)
    }

    private fun focusOn(repeaterId: Long, fromMapTap: Boolean) {
        CarMemory.focusedRepeaterId = repeaterId
        focusRequest.value = repeaterId
        if (!fromMapTap) {
            renderer.focusRepeater(repeaterId)
        }
    }

    private companion object {
        const val COMPASS_SAMPLE_MS = 1_000L

        /** Google allows ten seconds for content to load; after this the driver is offered a place instead. */
        const val FIX_WAIT_MS = 7_000L
    }
}

/** Remembers the driver's choices for as long as the app's process lives, so reopening the app restores them. */
internal object CarMemory {
    @Volatile
    var focusedRepeaterId: Long? = null

    /** A place picked on the car screen, or null to go by the phone app's setting. */
    @Volatile
    var place: PresetLocation? = null
}
