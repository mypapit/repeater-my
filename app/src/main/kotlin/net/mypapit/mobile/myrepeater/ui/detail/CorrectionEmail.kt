package net.mypapit.mobile.myrepeater.ui.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import net.mypapit.mobile.myrepeater.data.db.Repeater
import net.mypapit.mobile.myrepeater.ui.DateFormats

/**
 * The draft e-mails a user can send to report wrong repeater details, or that
 * they heard a repeater.
 *
 * The app never sends anything itself: it only opens the phone's e-mail app
 * with the address, subject and body filled in, for the user to edit and send.
 * The text is in English whatever the app language, because the maintainer
 * reads it.
 */
object CorrectionEmail {
    const val ADDRESS = "mypapit+repeater@gmail.com"
    const val INTRO = "State which repeater details that needs correction"

    private const val NOT_LISTED = "-"

    fun subject(repeater: Repeater): String = "${repeater.callsign} - Repeater Info Corrections"

    fun body(repeater: Repeater): String = draft(INTRO, repeater)

    fun heardSubject(repeater: Repeater): String = "${repeater.callsign} - Repeater Heard"

    fun heardBody(repeater: Repeater, heardAt: Long): String =
        draft("Heard on air: ${DateFormats.malaysiaDateTime(heardAt, use24Hour = true)}", repeater)

    private fun draft(intro: String, repeater: Repeater): String = buildString {
        appendLine(intro)
        appendLine()
        appendLine("Repeater callsign: ${repeater.callsign}")
        appendLine("Freq: ${RepeaterText.frequency(repeater) ?: NOT_LISTED}")
        appendLine("Offset: ${RepeaterText.offset(repeater) ?: NOT_LISTED}")
        appendLine("Tone: ${repeater.tone.ifBlank { NOT_LISTED }}")
        appendLine("Club name: ${repeater.clubFullName.ifBlank { NOT_LISTED }}")
        appendLine("Location: ${RepeaterText.place(repeater) ?: NOT_LISTED}")
        append("Club: ${repeater.club.ifBlank { NOT_LISTED }}")
    }

    /**
     * Opens an e-mail app on the correction draft.
     *
     * @return false when the phone has no e-mail app to open
     */
    fun open(context: Context, repeater: Repeater): Boolean = open(context, subject(repeater), body(repeater))

    /** As [open], for the draft saying the repeater was heard at [heardAt] (epoch millis). */
    fun openHeard(context: Context, repeater: Repeater, heardAt: Long): Boolean =
        open(context, heardSubject(repeater), heardBody(repeater, heardAt))

    private fun open(context: Context, subject: String, body: String): Boolean {
        // Both the mailto: query and the extras are set: mail apps differ in which they read.
        val uri = Uri.parse("mailto:$ADDRESS?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri)
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(ADDRESS))
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, body)
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
