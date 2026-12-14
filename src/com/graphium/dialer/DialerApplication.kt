package com.graphium.dialer

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors
import com.graphium.dialer.ui.fragment.ConfigurationsFragment

class DialerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
        
        val themeMode = com.graphium.dialer.ui.theme.DialerPrefs.getTheme(this)
        val mode = when (themeMode) {
            com.graphium.dialer.ui.theme.DialerPrefs.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            com.graphium.dialer.ui.theme.DialerPrefs.THEME_DARK,
            com.graphium.dialer.ui.theme.DialerPrefs.THEME_AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)

        // Call recording is BCR's engine (bcr/): its set up, as BCR's RecorderApplication.
        com.chiller3.bcr.Logcat.init(this)
        com.chiller3.bcr.Notifications(this).updateChannels()
        com.chiller3.bcr.Preferences(this).apply {
            migrateTemplate()
            migrateAudioSource()
        }
    }
}
