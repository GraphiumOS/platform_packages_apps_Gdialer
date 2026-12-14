package com.graphium.dialer.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.graphium.dialer.service.CallManager
import com.graphium.dialer.service.CallUiState
import kotlinx.coroutines.flow.StateFlow

/**
 * Senior AOSP-style ViewModel for the Call Screen.
 * Purely reactive: it observes the CallManager and exposes state.
 * It contains zero business logic, only delegation to the Manager.
 */
class CallViewModel : ViewModel() {

    val uiState: StateFlow<CallUiState> = CallManager.uiState

    fun acceptCall() {
        CallManager.accept()
    }

    fun rejectCall() {
        CallManager.reject()
    }

    fun disconnectCall() {
    }

    fun toggleMute() {
    }

    fun toggleHold() {
        CallManager.toggleHold()
    }

    fun switchCall() {
        CallManager.switchCall()
    }

    fun mergeCalls() {
        CallManager.merge()
    }

    fun setAudioRoute(route: Int) {
        CallManager.setAudioRoute(route)
    }
    
    fun sendDtmf(digit: Char) {
    }
    
    fun stopDtmf() {
    }
}
