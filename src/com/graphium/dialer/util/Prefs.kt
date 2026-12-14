package com.graphium.dialer.util

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager

/**
 * SharedPreferences in device-protected storage. The in-call UI and call screening run before
 * the first unlock after a reboot (the dialer is direct boot aware, so that calls, emergency
 * calls included, have a UI then), when credential-encrypted preferences can't be read.
 * Preferences of earlier versions are moved over once the user is unlocked.
 */
object Prefs {
    private val migrated = mutableSetOf<String>()

    fun get(context: Context, name: String): SharedPreferences {
        val deContext = context.createDeviceProtectedStorageContext()
        synchronized(migrated) {
            if (name !in migrated && isUserUnlocked(context)) {
                deContext.moveSharedPreferencesFrom(context, name)
                migrated += name
            }
        }
        return deContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    }

    fun isUserUnlocked(context: Context): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true
}
