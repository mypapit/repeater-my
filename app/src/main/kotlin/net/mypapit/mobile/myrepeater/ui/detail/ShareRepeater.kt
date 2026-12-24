package net.mypapit.mobile.myrepeater.ui.detail

import android.content.Context
import android.content.Intent
import net.mypapit.mobile.myrepeater.data.db.Repeater

/** Shares one repeater as plain text through the phone's own share sheet. */
object ShareRepeater {
    const val APP_LINK = "https://play.google.com/store/apps/details?id=net.mypapit.mobile.myrepeater"

    /** Only what the source lists is included; missing values are left out. */
    fun text(repeater: Repeater): String = listOfNotNull(
        listOfNotNull(repeater.callsign, RepeaterText.place(repeater)).joinToString(" - "),
        RepeaterText.frequency(repeater)?.let { "Listen: $it" },
        RepeaterText.offset(repeater)?.let { "Offset: $it" },
        repeater.tone.ifBlank { null }?.let { "Tone: $it" },
        repeater.mode.ifBlank { null }?.let { "Mode: $it" },
        "",
        "From Repeater.MY: $APP_LINK",
    ).joinToString("\n")

    fun open(context: Context, repeater: Repeater) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, repeater.callsign)
            .putExtra(Intent.EXTRA_TEXT, text(repeater))
        context.startActivity(Intent.createChooser(send, null))
    }
}
