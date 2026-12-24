package net.mypapit.mobile.myrepeater.ui.detail

import net.mypapit.mobile.myrepeater.data.db.Repeater
import net.mypapit.mobile.myrepeater.ui.list.RepeaterFormat

/** Repeater values as plain text for e-mails and shared messages. Null when not listed. */
internal object RepeaterText {
    fun frequency(repeater: Repeater): String? =
        repeater.downlinkMhz?.let { "${RepeaterFormat.frequency(it)} MHz" }

    /** Uses a plain hyphen, not the typographic minus shown on screen, so it survives any app. */
    fun offset(repeater: Repeater): String? =
        repeater.offsetMhz?.let { "${RepeaterFormat.offset(it).replace('−', '-')} MHz" }

    fun place(repeater: Repeater): String? =
        listOf(repeater.location, repeater.state).filter { it.isNotBlank() }.joinToString(", ").ifBlank { null }
}
