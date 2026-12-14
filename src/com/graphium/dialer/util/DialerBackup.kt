package com.graphium.dialer.util

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import org.json.JSONArray
import org.json.JSONObject

/**
 * Saves the dialer settings, the call blocking rules and the call recording options to a JSON
 * file and puts them back. Loading only writes the values that are in the file.
 *
 * Left out on purpose: the recording folder (its access grant doesn't survive a reflash), the
 * recent blocked callers, notification counters and debug options.
 */
object DialerBackup {
    private const val FORMAT = 1
    private const val TYPE = "graphium-dialer-settings"

    private val SKIP_EXACT = setOf(
        "output_dir", "next_notification_id", "version", "migrate_direct_boot",
        "debug_mode", "default_sim_id",
    )
    private val SKIP_PREFIX = listOf("recent.")

    class Result(val applied: Int, val skipped: Int)

    /** The preference files that are saved, by the name used in the backup file. */
    private fun sources(context: Context): Map<String, SharedPreferences> {
        val de = context.createDeviceProtectedStorageContext()
        return linkedMapOf(
            "dialer" to Prefs.get(context, "dialer_prefs"),
            "blocking" to Prefs.get(context, "blocking_prefs"),
            "recording" to PreferenceManager.getDefaultSharedPreferences(de),
        )
    }

    private fun skip(key: String) = key in SKIP_EXACT || SKIP_PREFIX.any { key.startsWith(it) }

    fun export(context: Context): String {
        val out = JSONObject()
        for ((name, prefs) in sources(context)) {
            val arr = JSONArray()
            for ((key, value) in prefs.all) {
                if (skip(key) || value == null) continue
                val e = JSONObject().put("key", key)
                when (value) {
                    is Boolean -> e.put("type", "bool").put("value", value)
                    is Int -> e.put("type", "int").put("value", value)
                    is Long -> e.put("type", "long").put("value", value)
                    is Float -> e.put("type", "float").put("value", value.toDouble())
                    is String -> e.put("type", "string").put("value", value)
                    is Set<*> -> e.put("type", "set").put("value", JSONArray(value.map { it.toString() }))
                    else -> continue
                }
                arr.put(e)
            }
            out.put(name, arr)
        }
        return JSONObject().put("format", FORMAT).put("type", TYPE).put("prefs", out).toString(2)
    }

    fun import(context: Context, json: String): Result {
        val root = JSONObject(json)
        require(root.optInt("format", -1) == FORMAT && root.optString("type") == TYPE) {
            "not a dialer backup"
        }
        val data = root.getJSONObject("prefs")
        var applied = 0
        var skipped = 0
        for ((name, prefs) in sources(context)) {
            val arr = data.optJSONArray(name) ?: continue
            val edit = prefs.edit()
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                val key = e.getString("key")
                if (skip(key)) { skipped++; continue }
                try {
                    when (e.getString("type")) {
                        "bool" -> edit.putBoolean(key, e.getBoolean("value"))
                        "int" -> edit.putInt(key, e.getInt("value"))
                        "long" -> edit.putLong(key, e.getLong("value"))
                        "float" -> edit.putFloat(key, e.getDouble("value").toFloat())
                        "string" -> edit.putString(key, e.getString("value"))
                        "set" -> {
                            val a = e.getJSONArray("value")
                            edit.putStringSet(key, (0 until a.length()).map { a.getString(it) }.toSet())
                        }
                        else -> { skipped++; continue }
                    }
                    applied++
                } catch (ex: Exception) {
                    skipped++
                }
            }
            edit.apply()
        }
        return Result(applied, skipped)
    }
}
