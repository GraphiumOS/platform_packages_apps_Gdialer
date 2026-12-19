package com.graphium.dialer.ui.controller

import android.telecom.Call
import android.telecom.CallAudioState
import android.widget.Toast
import com.graphium.dialer.R
import com.graphium.dialer.service.CallManager
import com.graphium.dialer.recording.RecordingManager
import com.graphium.dialer.service.CallUiState
import com.graphium.dialer.model.AudioRoute
import com.graphium.dialer.ui.view.CallControlButton

class MuteControl(view: CallControlButton) : BaseCallControl(view) {
    override fun isAvailable(state: CallUiState): Boolean = !state.isIncoming
    override fun isActive(state: CallUiState): Boolean = state.isMuted
    override fun update(state: CallUiState) {
        super.update(state)
        val realMuted = CallManager.getService()?.callAudioState?.isMuted ?: false
        view.setCheckedSilently(realMuted)
    }
}

class HoldControl(view: CallControlButton) : BaseCallControl(view) {
    override fun isAvailable(state: CallUiState): Boolean = !state.isIncoming
    override fun isActive(state: CallUiState): Boolean = state.isOnHold
    override fun update(state: CallUiState) {
        super.update(state)
        val isHold = state.primaryCall?.state == Call.STATE_HOLDING
        view.setCheckedSilently(isHold)
    }
}

class RecordControl(view: CallControlButton) : BaseCallControl(view) {
    override fun isAvailable(state: CallUiState): Boolean = !state.isIncoming
    override fun isActive(state: CallUiState): Boolean =
        RecordingManager.isRecording(state.primaryCall)

    /** A call can be recorded once it is connected. */
    override fun isEnabled(state: CallUiState): Boolean =
        state.primaryCall?.state == Call.STATE_ACTIVE || state.primaryCall?.state == Call.STATE_HOLDING

    override fun update(state: CallUiState) {
        super.update(state)
        val recording = isActive(state)
        view.alpha = if (isEnabled(state)) 1f else 0.5f
        view.setCheckedSilently(recording)
        view.setRecording(recording)
        // What a tap does now: start, pause or resume
        val status = RecordingManager.status(state.primaryCall)
        val (label, icon) = when {
            status == null -> R.string.record to R.drawable.ic_fiber_manual_record
            status.paused -> R.string.recording_resume to R.drawable.ic_play_arrow
            else -> R.string.recording_pause to R.drawable.ic_pause
        }
        view.setText(view.context.getString(label))
        view.setIconResource(icon)
    }
}

class KeypadControl(view: CallControlButton) : BaseCallControl(view) {
    private var isShowing = false
    override fun isAvailable(state: CallUiState): Boolean = !state.isIncoming
    override fun isActive(state: CallUiState): Boolean = isShowing

     fun update(isShowing : Boolean) {
        view.setChecked(isShowing)
    }
    fun toggleKeypad(): Boolean {
        isShowing = !isShowing
        view.setChecked(isShowing)
        return isShowing
    }
}

class AddCallControl(view: CallControlButton) : BaseCallControl(view) {
    override fun isAvailable(state: CallUiState): Boolean = !state.isIncoming
    override fun isActive(state: CallUiState): Boolean = false
}

class MergeControl(view: CallControlButton) : BaseCallControl(view) {
    override fun isAvailable(state: CallUiState): Boolean = state.canMerge
    override fun isActive(state: CallUiState): Boolean = false
}

class SwapControl(view: CallControlButton) : BaseCallControl(view) {
    override fun isAvailable(state: CallUiState): Boolean = state.canSwap
    override fun isActive(state: CallUiState): Boolean = false
}

class AudioRouteControl(view: CallControlButton) : BaseCallControl(view) {
    override fun isAvailable(state: CallUiState): Boolean = !state.isIncoming
    override fun isActive(state: CallUiState): Boolean = state.audioRoute == CallAudioState.ROUTE_SPEAKER

    override fun update(state: CallUiState) {
        super.update(state)
        updateIconAndText(state.audioRoute)
        view.setCheckedSilently(state.audioRoute == CallAudioState.ROUTE_SPEAKER)
    }

    private fun updateIconAndText(route: Int) {
        val audioRoute = AudioRoute.fromRoute(route)
        if (audioRoute != null) {
            view.setIconResource(audioRoute.iconRes)
            view.setText(view.context.getString(audioRoute.stringRes))
        } else {
            view.setIconResource(R.drawable.ic_volume_up)
            view.setText("Audio")
        }
    }
}
