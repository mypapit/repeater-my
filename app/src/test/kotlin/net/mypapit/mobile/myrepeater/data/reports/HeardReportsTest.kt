package net.mypapit.mobile.myrepeater.data.reports

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.mypapit.mobile.myrepeater.data.db.Repeater
import net.mypapit.mobile.myrepeater.data.db.RepeaterStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HeardReportsTest {

    private val vhf = Repeater(
        id = 1, callsign = "9M2RKK", location = "", state = "", latitude = null, longitude = null, band = "2m",
        downlinkMhz = 147.98, uplinkMhz = null, offsetMhz = null, tone = "", mode = "FM", club = "", clubFullName = "",
        linkedNetwork = "", status = RepeaterStatus.ON_AIR, lastReviewed = "", source = "", repeaterBookId = "",
        notes = "",
    )
    private val uhf = vhf.copy(id = 2, band = "70cm", downlinkMhz = 439.6)
    private val dmr = vhf.copy(id = 3, mode = "DMR")

    @Test
    fun `a mark survives a list refresh, stays on one machine, and can be undone`() = runBlocking {
        val reports = HeardReports(ApplicationProvider.getApplicationContext<Context>())

        reports.mark(vhf, 1_000L)
        val refreshed = vhf.copy(id = 99)
        assertEquals(1_000L, reports.heardAt.first()[HeardReports.key(refreshed)])
        assertEquals(null, reports.heardAt.first()[HeardReports.key(uhf)])
        assertEquals(null, reports.heardAt.first()[HeardReports.key(dmr)])

        reports.mark(vhf, 2_000L)
        assertEquals(mapOf(HeardReports.key(vhf) to 2_000L), reports.heardAt.first())

        reports.clear(vhf)
        assertEquals(emptyMap<String, Long>(), reports.heardAt.first())
    }
}
