package com.graphium.dialer.service

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import com.graphium.dialer.ui.activity.CallScreenActivity
import com.graphium.dialer.util.getStateCompat
import com.graphium.dialer.util.isOutgoing
import com.graphium.dialer.notification.CallNotificationManager
import com.graphium.dialer.util.ContactHelper
import com.graphium.dialer.recording.RecordingManager

class MyInCallService : InCallService()  {
    private val callNotificationManager by lazy { CallNotificationManager(this) }
    private val powerManager by lazy { getSystemService(Context.POWER_SERVICE) as PowerManager }
    private val keyguardManager by lazy { getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }

    private val callListener = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            try {
                if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
                    if (CallManager.getPhoneState() == NoCall) {
                        callNotificationManager.cancelNotification()
                    } else {
                        callNotificationManager.setupNotification()
                    }
                } else {
                    callNotificationManager.setupNotification()
                }
            } catch (e: Exception) {
                android.util.Log.e("MyInCallService", "Failed to update call notification", e)
            }
            if (state == Call.STATE_RINGING && !CallScreenActivity.isVisible) {
                launchCallScreen()
            }
        }
    }

    private fun launchCallScreen() {
        try {
            val intent = CallScreenActivity.getStartIntent(this)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: Exception) {
            // Fallback to notification full-screen intent if activity start fails
            android.util.Log.e("MyInCallService", "Failed to launch CallScreenActivity", e)
        }
    }


    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        CallManager.onCallAdded(call)
        CallManager.setService(this)
        call.registerCallback(callListener)

        try {
            callNotificationManager.setupNotification()
        } catch (e: Exception) {
            android.util.Log.e("MyInCallService", "Failed to post call notification", e)
        }
        // BCR's engine follows the call from here: it records once the call is active.
        RecordingManager.onCallAdded(call)

        // Always launch the full-screen call screen for incoming and outgoing calls so the
        // incoming UI is visible reliably even when heads-up notifications are routed to the
        // Dynamic Island or the device is locked/screen off.
        launchCallScreen()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callListener)
        RecordingManager.onCallRemoved(call)
        val wasPrimaryCall = call == CallManager.getPrimaryCall()
        CallManager.onCallRemoved(call)
        if (CallManager.getPhoneState() == NoCall) {
            CallManager.clearService()
            callNotificationManager.cancelNotification()
        } else {
            callNotificationManager.setupNotification()
            if (wasPrimaryCall) {
                val intent = CallScreenActivity.getStartIntent(this)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
        }

    }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        if (audioState != null) {
            CallManager.onAudioStateChanged(audioState)
        }
        // the notification (and the Dynamic Island) show the mute and speaker state
        refreshForeground()
    }

    override fun onCallEndpointChanged(endpoint: CallEndpoint) {
        super.onCallEndpointChanged(endpoint)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            CallManager.onCallEndpointChanged(endpoint)
        }
        refreshForeground()
    }

    override fun onAvailableCallEndpointsChanged(endpoints: List<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(endpoints)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            CallManager.onAvailableCallEndpointsChanged(endpoints)
        }
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            CallManager.onMuteStateChanged(isMuted)
        }
        refreshForeground()
    }

    override fun onCreate() {
        super.onCreate()
        RecordingManager.attach(this)
    }

    /** BCR's recording notification actions: pause, resume, keep, delete. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        RecordingManager.handleIntent(intent)
        return START_NOT_STICKY
    }

    /** Updates the call notification and the foreground service types (microphone). */
    fun refreshForeground() {
        if (CallManager.getPhoneState() != NoCall) callNotificationManager.setupNotification()
    }

    override fun onDestroy() {
        RecordingManager.detach()
        super.onDestroy()
        callNotificationManager.cancelNotification()
    }
}
