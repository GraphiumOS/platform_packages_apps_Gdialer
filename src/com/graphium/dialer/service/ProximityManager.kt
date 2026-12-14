package com.graphium.dialer.service

import android.content.Context
import android.os.PowerManager
import android.util.Log

class ProximityManager(context: Context) {
    private val TAG = "ProximityManager"
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var wakeLock: PowerManager.WakeLock? = null

    init {
        try {
            if (powerManager.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                wakeLock = powerManager.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "MyDialer:ProximityWakeLock")
            } else {
                Log.w(TAG, "Proximity wake lock not supported on this device")
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Failed to create wake lock: permission missing", e)
        }
    }
    fun acquire() {
        if (wakeLock?.isHeld == false) {
            Log.d(TAG, "Acquiring proximity wake lock")
            wakeLock?.acquire()
        }
    }

    fun release() {
        if (wakeLock?.isHeld == true) {
            Log.d(TAG, "Releasing proximity wake lock")
            wakeLock?.release()
        }
    }
}
