package com.graphium.dialer.ui.activity.settings

import android.content.Context
import com.graphium.dialer.util.Prefs

/** The call blocking rules, read by the screening service. */
class Rules(context: Context) {
    private val prefs = Prefs.get(context, PREFS)

    val blockHidden get() = prefs.getBoolean("block_hidden", false)
    val blockUnknown get() = prefs.getBoolean("block_unknown", false)
    val allowContacts get() = prefs.getBoolean("allow_contacts", true)
    val allowRepeat get() = prefs.getBoolean("allow_repeat", false)
    val silence get() = prefs.getBoolean("block_silence", false)
    private val patterns get() = (prefs.getString("block_patterns", "") ?: "")
        .split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * Whether [number] matches a pattern: digits (and +) compared as a prefix, with `*` for
     * any digits and `?` for one digit, e.g. "+91140", "1800*", "+44 20 ????".
     */
    fun matchesPattern(number: String): Boolean {
        val n = number.filter { it.isDigit() || it == '+' }
        return patterns.any { p ->
            val clean = p.filter { it.isDigit() || it == '+' || it == '*' || it == '?' }
            if (clean.isEmpty()) return@any false
            val regex = Regex(clean.map {
                when (it) { '*' -> "\\d*"; '?' -> "\\d"; '+' -> "\\+"; else -> it.toString() }
            }.joinToString("") + ".*")
            regex.matches(n)
        }
    }

    // A caller blocked a moment ago and calling again may have something urgent.
    fun recentlyBlocked(number: String, now: Long): Boolean =
        now - prefs.getLong("recent.${key(number)}", 0L) in 0..REPEAT_WINDOW_MS

    fun rememberBlocked(number: String, now: Long) {
        prefs.edit().putLong("recent.${key(number)}", now).apply()
    }

    private fun key(number: String) = number.filter { it.isDigit() }.takeLast(10)

    companion object {
        const val PREFS = "blocking_prefs"
        const val REPEAT_WINDOW_MS = 3 * 60 * 1000L
    }
}
