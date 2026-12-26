package net.mypapit.mobile.myrepeater.data.reports

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import net.mypapit.mobile.myrepeater.data.db.Repeater

private val Context.heardStore by preferencesDataStore(name = "heard")

/**
 * When the user last marked each repeater as heard. Kept on this phone only:
 * nothing is sent unless the user e-mails a report themselves.
 */
class HeardReports(private val context: Context) {

    /** Epoch millis of the last "heard" mark, by [key]. */
    val heardAt: Flow<Map<String, Long>> = context.heardStore.data.map { prefs ->
        prefs.asMap().entries.mapNotNull { (key, value) -> (value as? Long)?.let { key.name to it } }.toMap()
    }

    suspend fun mark(repeater: Repeater, millis: Long) {
        context.heardStore.edit { it[longPreferencesKey(key(repeater))] = millis }
    }

    suspend fun clear(repeater: Repeater) {
        context.heardStore.edit { it.remove(longPreferencesKey(key(repeater))) }
    }

    companion object {
        /**
         * Row ids change whenever the list is downloaded again, and one callsign can
         * have several machines, so a repeater is known by callsign, frequency and mode.
         * Mode matters: 9M4RPJ is listed as both FM and DMR on one frequency.
         */
        fun key(repeater: Repeater): String = "${repeater.callsign}|${repeater.downlinkMhz ?: "-"}|${repeater.mode}"
    }
}
