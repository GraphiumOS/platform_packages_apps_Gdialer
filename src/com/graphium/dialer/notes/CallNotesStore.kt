package com.graphium.dialer.notes

import android.content.Context
import android.telephony.PhoneNumberUtils
import com.graphium.dialer.util.Prefs
import org.json.JSONArray
import org.json.JSONObject

/**
 * Notes taken during a call. A note remembers how far into the call it was added, so the call
 * log can show "15:30 of 30:09" next to it. Notes are matched to a call log entry by the call's
 * start time and number. Device-protected storage, like the recording index.
 */
object CallNotesStore {
    private const val PREFS = "call_notes"
    private const val KEY = "notes"
    private const val MATCH_TOLERANCE_MS = 3000L
    private const val MAX_NOTES = 2000

    data class Note(val callTime: Long, val number: String, val offsetSec: Int, val text: String)

    private fun load(context: Context): MutableList<Note> {
        val json = Prefs.get(context, PREFS).getString(KEY, null) ?: return mutableListOf()
        val array = try { JSONArray(json) } catch (e: Exception) { return mutableListOf() }
        val list = mutableListOf<Note>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            list.add(Note(o.optLong("t"), o.optString("n"), o.optInt("o"), o.optString("x")))
        }
        return list
    }

    @Synchronized
    fun add(context: Context, callTime: Long, number: String, offsetSec: Int, text: String) {
        val list = load(context)
        list.add(Note(callTime, number, offsetSec.coerceAtLeast(0), text.trim()))
        val keep = if (list.size > MAX_NOTES) list.takeLast(MAX_NOTES) else list
        val array = JSONArray()
        keep.forEach {
            array.put(JSONObject().put("t", it.callTime).put("n", it.number)
                .put("o", it.offsetSec).put("x", it.text))
        }
        Prefs.get(context, PREFS).edit().putString(KEY, array.toString()).apply()
    }

    /** The notes of the call a call log entry (date, number) describes, in call order. */
    @Synchronized
    fun forCall(context: Context, callDate: Long, number: String): List<Note> =
        load(context).filter {
            Math.abs(it.callTime - callDate) <= MATCH_TOLERANCE_MS && sameNumber(it.number, number)
        }.sortedBy { it.offsetSec }

    /** "15:30", or "1:05:30" past an hour. */
    fun formatOffset(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format("%d:%02d:%02d", h, m, sec) else String.format("%02d:%02d", m, sec)
    }

    private fun sameNumber(a: String, b: String): Boolean {
        val na = a.replace(Regex("[^0-9+*#]"), "")
        val nb = b.replace(Regex("[^0-9+*#]"), "")
        return na == nb || (na.isNotEmpty() && nb.isNotEmpty() && PhoneNumberUtils.compare(na, nb))
    }
}
