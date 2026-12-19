package com.graphium.dialer.ui.theme

import android.content.Context
import android.content.SharedPreferences
import com.graphium.dialer.util.Prefs

/**
 * Direct-boot-safe preferences wrapper for Gdialer, preserving all existing
 * ConfigurationsFragment keys while adding Expressive AMOLED & Dynamic Color options.
 */
object DialerPrefs {
    const val PREFS_NAME = "dialer_prefs"

    const val KEY_THEME = "theme_pref"
    const val THEME_LIGHT = 0
    const val THEME_DARK = 1
    const val THEME_SYSTEM = 2
    const val THEME_AMOLED = 3

    const val KEY_DYNAMIC_COLOR = "dynamic_color_pref"

    const val KEY_SORT_BY = "sort_by_pref"
    const val SORT_FIRST_NAME = 0
    const val SORT_LAST_NAME = 1

    const val KEY_NAME_DISPLAY = "name_display_pref"
    const val DISPLAY_FIRST_LAST = 0
    const val DISPLAY_LAST_FIRST = 1

    const val KEY_CALL_STYLE = "call_screen_style"
    const val STYLE_PHOTO = 0
    const val STYLE_PLAIN = 1
    const val STYLE_DARK = 2

    const val KEY_INCOMING_CONTROLS = "incoming_call_controls"
    const val INCOMING_BUTTONS = 0
    const val INCOMING_SLIDER = 1

    const val KEY_BLUR_VALUE = "call_screen_blur_value"
    const val KEY_DEFAULT_SIM_ID = "default_sim_id"

    private fun prefs(context: Context): SharedPreferences = Prefs.get(context, PREFS_NAME)

    fun getTheme(context: Context): Int = prefs(context).getInt(KEY_THEME, THEME_SYSTEM)
    fun setTheme(context: Context, mode: Int) {
        prefs(context).edit().putInt(KEY_THEME, mode).apply()
    }

    fun isDynamicColor(context: Context): Boolean = prefs(context).getBoolean(KEY_DYNAMIC_COLOR, true)
    fun setDynamicColor(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun getSortBy(context: Context): Int = prefs(context).getInt(KEY_SORT_BY, SORT_FIRST_NAME)
    fun setSortBy(context: Context, sort: Int) {
        prefs(context).edit().putInt(KEY_SORT_BY, sort).apply()
    }

    fun getNameDisplay(context: Context): Int = prefs(context).getInt(KEY_NAME_DISPLAY, DISPLAY_FIRST_LAST)
    fun setNameDisplay(context: Context, display: Int) {
        prefs(context).edit().putInt(KEY_NAME_DISPLAY, display).apply()
    }

    fun getCallStyle(context: Context): Int = prefs(context).getInt(KEY_CALL_STYLE, STYLE_PHOTO)
    fun setCallStyle(context: Context, style: Int) {
        prefs(context).edit().putInt(KEY_CALL_STYLE, style).apply()
    }

    fun getIncomingControls(context: Context): Int =
        prefs(context).getInt(KEY_INCOMING_CONTROLS, INCOMING_BUTTONS)

    fun setIncomingControls(context: Context, controls: Int) {
        prefs(context).edit().putInt(KEY_INCOMING_CONTROLS, controls).apply()
    }

    fun getBlurValue(context: Context): Int = prefs(context).getInt(KEY_BLUR_VALUE, 30).coerceIn(0, 50)
    fun setBlurValue(context: Context, blur: Int) {
        prefs(context).edit().putInt(KEY_BLUR_VALUE, blur.coerceIn(0, 50)).apply()
    }

    fun getDefaultSimId(context: Context): Int = prefs(context).getInt(KEY_DEFAULT_SIM_ID, -1)
    fun setDefaultSimId(context: Context, simId: Int) {
        prefs(context).edit().putInt(KEY_DEFAULT_SIM_ID, simId).apply()
    }
}
