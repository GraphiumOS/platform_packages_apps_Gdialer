package com.graphium.dialer.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.graphium.dialer.util.ACTION_MUTE_CALL
import com.graphium.dialer.util.ACTION_SPEAKER_CALL
import android.telecom.CallAudioState
import com.graphium.dialer.ui.activity.CallScreenActivity
import com.graphium.dialer.service.CallManager
import com.graphium.dialer.util.ACTION_ACCEPT_CALL
import com.graphium.dialer.util.ACTION_HANGUP_CALL
import com.graphium.dialer.util.ACTON_REJECT_CALL

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ACCEPT_CALL -> {
                CallManager.accept()
                val intentCall = CallScreenActivity.getStartIntent(context)
                intentCall.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intentCall)
            }
            ACTION_HANGUP_CALL, ACTON_REJECT_CALL -> CallManager.reject()
            ACTION_MUTE_CALL -> {
                val isMuted = CallManager.uiState.value.isMuted
                CallManager.setMute(!isMuted)
            }
            ACTION_SPEAKER_CALL -> {
                val isSpeaker = CallManager.uiState.value.audioRoute == CallAudioState.ROUTE_SPEAKER
                val newRoute = if (isSpeaker) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER
                CallManager.setAudioRoute(newRoute)
            }
        }
    }
}
