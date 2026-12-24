package net.mypapit.mobile.myrepeater.ui.detail

import net.mypapit.mobile.myrepeater.data.db.Repeater
import net.mypapit.mobile.myrepeater.data.db.RepeaterStatus
import net.mypapit.mobile.myrepeater.ui.DateFormats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeaterMessagesTest {

    private val repeater = Repeater(
        callsign = "9M4RXA", location = "Sedim", state = "Kedah", latitude = 5.4, longitude = 100.8, band = "70cm",
        downlinkMhz = 439.675, uplinkMhz = 434.675, offsetMhz = -5.0, tone = "88.5", mode = "FM", club = "MARTS",
        clubFullName = "", linkedNetwork = "", status = RepeaterStatus.ON_AIR, lastReviewed = "", source = "",
        repeaterBookId = "", notes = "",
    )

    @Test
    fun `shared text lists the details needed to program a radio`() {
        assertEquals(
            listOf(
                "9M4RXA - Sedim, Kedah", "Listen: 439.675 MHz", "Offset: -5 MHz", "Tone: 88.5", "Mode: FM", "",
                "From Repeater.MY: ${ShareRepeater.APP_LINK}",
            ),
            ShareRepeater.text(repeater).lines(),
        )
    }

    @Test
    fun `shared text leaves out what is not listed`() {
        val bare = repeater.copy(location = "", state = "", downlinkMhz = null, offsetMhz = null, tone = "", mode = "")
        assertEquals(
            listOf("9M4RXA", "", "From Repeater.MY: ${ShareRepeater.APP_LINK}"),
            ShareRepeater.text(bare).lines(),
        )
    }

    @Test
    fun `heard report says when it was heard`() {
        val lines = CorrectionEmail.heardBody(repeater, 1_794_603_960_000L).lines()
        assertEquals("9M4RXA - Repeater Heard", CorrectionEmail.heardSubject(repeater))
        assertEquals("Heard on air: 14/11/2026 05:06 MYT", lines.first())
        assertTrue("Freq: 439.675 MHz" in lines)
    }

    @Test
    fun `today is judged by the Malaysian calendar`() {
        // 13/11/2026 21:06 UTC is 05:06 on the 14th in Malaysia; three hours on is 08:06 the same day.
        val heard = 1_794_603_960_000L
        val hour = 3_600_000L
        assertTrue(DateFormats.sameMalaysiaDay(heard, heard + 3 * hour))
        assertFalse(DateFormats.sameMalaysiaDay(heard, heard - 6 * hour))
        assertFalse(DateFormats.sameMalaysiaDay(heard, heard + 24 * hour))
    }
}
