package com.graphium.dialer.service

import android.annotation.SuppressLint
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.os.OutcomeReceiver
import java.util.concurrent.Executors
import androidx.annotation.RequiresApi
import com.graphium.dialer.model.AudioRoute
import com.graphium.dialer.util.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet

class CallManager {
    companion object {
        @SuppressLint("StaticFieldLeak")
        private var inCallServiceRef: WeakReference<InCallService>? = null

        var inCallService: InCallService?
            get() = getService()
            set(value) {
                if (value != null) {
                    setService(value)
                } else {
                    clearService()
                }
            }

        fun setService(service: InCallService) {
            inCallServiceRef = WeakReference(service)
        }

        private val _uiState = MutableStateFlow(CallUiState())
        val uiState: StateFlow<CallUiState> = _uiState
        fun getService(): InCallService? = inCallServiceRef?.get()
        private var call: Call? = null
        private val calls = CopyOnWriteArrayList<Call>()
        private val callbacks = java.util.concurrent.ConcurrentHashMap<Call, Call.Callback>()
        private val listeners = CopyOnWriteArraySet<CallManagerListener>()
        private var availableEndpoints = emptyList<CallEndpoint>()


        fun onCallAdded(call: Call) {
            if (!calls.contains(call)) calls.add(call)
            val callback = object : Call.Callback() {
                @RequiresApi(Build.VERSION_CODES.O)
                override fun onStateChanged(call: Call, state: Int) {
                    updateState()
                }

                @RequiresApi(Build.VERSION_CODES.O)
                override fun onDetailsChanged(call: Call, details: Call.Details) {
                    updateState()
                }

                @RequiresApi(Build.VERSION_CODES.O)
                override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>) {
                    updateState()
                }

                // Calls joining or leaving a conference change which calls are on screen.
                override fun onParentChanged(call: Call, parent: Call?) {
                    updateState()
                }

                override fun onChildrenChanged(call: Call, children: MutableList<Call>) {
                    updateState()
                }

                override fun onCallDestroyed(call: Call) {
                    removeCall(call)
                }
            }
            callbacks.put(call, callback)?.let { call.unregisterCallback(it) }
            call.registerCallback(callback)
            // The call screen and notification follow the state (the incoming call becomes the
            // primary one while another call goes on); the listeners hear of it from there.
            updateState()
        }

        @RequiresApi(Build.VERSION_CODES.O)
        fun onCallRemoved(call: Call) {
            removeCall(call)
        }

        private fun removeCall(call: Call) {
            callbacks.remove(call)?.let { call.unregisterCallback(it) }
            calls.remove(call)
            updateState()
        }

        /** Calls of the phone as the user sees them: a conference's participants are inside it. */
        private fun topLevelCalls(): List<Call> = calls.filter {
            it.parent == null && it.state != Call.STATE_DISCONNECTED &&
                it.state != Call.STATE_DISCONNECTING
        }

        /** Most important first: ringing, being placed, active, on hold. */
        private fun importance(call: Call): Int = when (call.getStateCompat()) {
            Call.STATE_RINGING -> 0
            Call.STATE_CONNECTING, Call.STATE_DIALING, Call.STATE_SELECT_PHONE_ACCOUNT,
            Call.STATE_PULLING_CALL -> 1
            Call.STATE_ACTIVE -> 2
            Call.STATE_HOLDING -> 3
            else -> 4
        }

        fun onAudioStateChanged(audioState: CallAudioState) {
            val route = AudioRoute.fromRoute(audioState.route) ?: return
            for (listener in listeners) {
                listener.onAudioStateChanged(route)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                updateState()
            } else {
                // Fallback for older versions if needed, though we primarily target O+
                updateState()
            }
        }

        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        fun onCallEndpointChanged(endpoint: CallEndpoint) {
            // Map CallEndpoint type to CallAudioState route for backward compatibility in our UI
            val route = when (endpoint.endpointType) {
                CallEndpoint.TYPE_SPEAKER -> CallAudioState.ROUTE_SPEAKER
                CallEndpoint.TYPE_BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
                CallEndpoint.TYPE_WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
                CallEndpoint.TYPE_EARPIECE -> CallAudioState.ROUTE_EARPIECE
                else -> CallAudioState.ROUTE_EARPIECE
            }
            
            val audioRoute = AudioRoute.fromRoute(route)
            if (audioRoute != null) {
                for (listener in listeners) {
                    listener.onAudioStateChanged(audioRoute)
                }
            }
            updateState()
        }

        fun getPhoneState(): PhoneState {
            // Any number of calls: incoming while on a call, an outgoing call while another is
            // on hold, a conference with a call beside it... sorted by what the user needs first.
            val sorted = topLevelCalls().sortedBy { importance(it) }
            return when (sorted.size) {
                0 -> NoCall
                1 -> SingleCall(sorted[0])
                else -> TwoCalls(sorted[0], sorted[1], sorted.drop(2))
            }
        }

        private fun getCallAudioState() = inCallServiceRef?.get()?.callAudioState

        fun getSupportedAudioRoutes(): Array<AudioRoute> {
            return AudioRoute.values().filter {
                val supportedRouteMask = getCallAudioState()?.supportedRouteMask
                if (supportedRouteMask != null) {
                    supportedRouteMask and it.route == it.route
                } else {
                    false
                }
            }.toTypedArray()
        }

        fun getCallAudioRoute() = AudioRoute.fromRoute(getCallAudioState()?.route)

        fun setAudioRoute(newRoute: Int) {
            val service = inCallServiceRef?.get() ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val targetEndpoint = availableEndpoints.find {
                    when (newRoute) {
                        CallAudioState.ROUTE_SPEAKER -> it.endpointType == CallEndpoint.TYPE_SPEAKER
                        CallAudioState.ROUTE_BLUETOOTH -> it.endpointType == CallEndpoint.TYPE_BLUETOOTH
                        CallAudioState.ROUTE_WIRED_HEADSET -> it.endpointType == CallEndpoint.TYPE_WIRED_HEADSET
                        CallAudioState.ROUTE_EARPIECE -> it.endpointType == CallEndpoint.TYPE_EARPIECE
                        else -> false
                    }
                }
                if (targetEndpoint != null) {
                    service.requestCallEndpointChange(targetEndpoint, Executors.newSingleThreadExecutor(), object : OutcomeReceiver<Void, CallEndpointException> {
                        override fun onResult(result: Void?) {}
                        override fun onError(error: CallEndpointException) {}
                    })
                    return
                }
            }
            service.setAudioRoute(newRoute)
        }

        @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        fun onAvailableCallEndpointsChanged(endpoints: List<CallEndpoint>) {
            availableEndpoints = endpoints
            updateState()
        }

        fun onMuteStateChanged(isMuted: Boolean) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                updateState()
            } else {
                updateState()
            }
        }

        fun updateState() {
            // remove all disconnected calls manually
            calls.removeAll { 
                it.state == Call.STATE_DISCONNECTED || it.state == Call.STATE_DISCONNECTING 
            }

            val phoneState = getPhoneState()
            val primaryCall = when (phoneState) {
                is NoCall -> null
                is SingleCall -> phoneState.call
                is TwoCalls -> phoneState.active
            }
            val secondaryCall = (phoneState as? TwoCalls)?.onHold

            val audioState = getCallAudioState()

            val state = primaryCall?.state ?: -1

            val topLevelCalls = topLevelCalls()
            val hasActive = topLevelCalls.any { it.state == Call.STATE_ACTIVE }
            val hasHolding = topLevelCalls.any { it.state == Call.STATE_HOLDING }

            // Merging and swapping are between the active call and one on hold.
            val canMerge = topLevelCalls.size >= 2 && hasActive && hasHolding
            val canSwap = topLevelCalls.size >= 2 && hasActive && hasHolding
            
            val isConference = primaryCall?.isConference() ?: false
            val conferenceParticipants = if (isConference) primaryCall?.children ?: emptyList() else emptyList()

            _uiState.value = CallUiState(
                primaryCall = primaryCall,
                callState = state,
                isIncoming = state == Call.STATE_RINGING,
                isActive = state == Call.STATE_ACTIVE,
                isMuted = audioState?.isMuted ?: false,
                isOnHold = state == Call.STATE_HOLDING,
                audioRoute = audioState?.route ?: CallAudioState.ROUTE_EARPIECE,
                audioState = audioState,
                callDuration = getCallStartTime(),
                canMerge = canMerge,
                canSwap = canSwap,
                isConference = isConference,
                conferenceParticipants = conferenceParticipants,
                secondaryCall = secondaryCall,
                callCount = topLevelCalls.size,
            )
            
            if (primaryCall == null) {
                call = null
            } else if (primaryCall != call) {
                call = primaryCall
                for (listener in listeners) {
                    listener.onPrimaryCallChanged(primaryCall)
                }
            } else {
                for (listener in listeners) {
                    listener.onStateChanged()
                }
            }
        }

        fun getPrimaryCall(): Call? {
            return call
        }

        fun getConferenceCalls(): List<Call> {
            return calls.find { it.isConference() }?.children ?: emptyList()
        }

        fun accept() {
            // The ringing call is the primary one; with another call going on, Telecom puts
            // that one on hold.
            (topLevelCalls().firstOrNull { it.getStateCompat() == Call.STATE_RINGING } ?: call)
                ?.answer(VideoProfile.STATE_AUDIO_ONLY)
        }

        /**
         * Rejects the ringing call and has the default messaging app send [text] to the caller.
         * Returns false if no call is ringing.
         */
        fun rejectWithMessage(text: String): Boolean {
            val target = call ?: return false
            if (target.getStateCompat() != Call.STATE_RINGING) return false
            target.reject(true, text)
            return true
        }

        fun reject() {
            val target = call ?: return
            val state = target.getStateCompat()
            if (state == Call.STATE_RINGING) {
                target.reject(false, null)
            } else if (state != Call.STATE_DISCONNECTED && state != Call.STATE_DISCONNECTING) {
                target.disconnect()
            }
        }

        fun toggleHold(): Boolean {
            val isOnHold = getState() == Call.STATE_HOLDING
            if (isOnHold) {
                call?.unhold()
            } else {
                call?.hold()
            }
            return !isOnHold
        }

        fun swap() {
            // Resuming the held call puts the active one on hold (Telecom does that).
            val held = topLevelCalls().filter { it.getStateCompat() == Call.STATE_HOLDING }
            val target = _uiState.value.secondaryCall?.takeIf { it.getStateCompat() == Call.STATE_HOLDING }
                ?: held.firstOrNull { it != call }
            target?.unhold()
        }

        fun merge() {
            val primaryCall = call ?: return
            val conferenceableCalls = primaryCall.conferenceableCalls
            if (conferenceableCalls.isNotEmpty()) {
                primaryCall.conference(conferenceableCalls.first())
            } else {
                if (primaryCall.hasCapability(Call.Details.CAPABILITY_MERGE_CONFERENCE)) {
                    primaryCall.mergeConference()
                }
            }
        }

        fun addListener(listener: CallManagerListener) {
            listeners.add(listener)
        }

        fun removeListener(listener: CallManagerListener) {
            listeners.remove(listener)
        }

        fun getState() = getPrimaryCall()?.getStateCompat()

        fun keypad(char: Char) {
            val currentCall = call ?: return
            currentCall.playDtmfTone(char)
            Handler(Looper.getMainLooper()).postDelayed({
                currentCall.stopDtmfTone()
            }, DIALPAD_TONE_LENGTH_MS)
        }

        fun switchCall() = swap()

        /** Ends the other call (the held one) and keeps the primary one. */
        fun endSecondaryCall() {
            _uiState.value.secondaryCall?.disconnect()
        }

        fun setMute(microphoneMute: Boolean) {
            inCallServiceRef?.get()?.setMuted(microphoneMute)
        }

        fun getCallStartTime() : Long {
            if (calls.isEmpty()) return 0
            
            // For conference or multiple calls, find the earliest connect time
            val earliestConnectTime = calls
                .map { it.details.connectTimeMillis }
                .filter { it > 0 }
                .minOrNull() ?: 0
                
            if (earliestConnectTime > 0) return earliestConnectTime

            // Fallback to creation time if not connected yet
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                calls.map { it.details.creationTimeMillis }.filter { it > 0 }.minOrNull() ?: 0
            } else {
                0
            }
        }

        fun clearService() {
            inCallServiceRef?.clear()
            inCallServiceRef = null
        }
    }
}

interface CallManagerListener {
    fun onStateChanged()
    fun onAudioStateChanged(audioState: AudioRoute)
    fun onPrimaryCallChanged(call: Call)
}
