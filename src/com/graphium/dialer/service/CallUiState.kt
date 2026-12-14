package com.graphium.dialer.service

import android.telecom.Call
import android.telecom.CallAudioState

/**
 * Immutable state representing the current UI needs of the Dialer.
 * This is the single source of truth for the CallScreenActivity.
 */
data class CallUiState(
    val primaryCall: Call? = null,
    val callState: Int = -1,
    val isIncoming: Boolean = false,
    val isActive: Boolean = false,
    val isMuted: Boolean = false,
    val isOnHold: Boolean = false,
    val audioRoute: Int = CallAudioState.ROUTE_EARPIECE,
    val audioState: CallAudioState? = null,
    val callDuration: Long = 0L,
    val canMerge: Boolean = false,
    val canSwap: Boolean = false,
    val isConference: Boolean = false,
    val conferenceParticipants: List<Call> = emptyList(),
    /** The other call while there are several (on hold, or the active one under a new call). */
    val secondaryCall: Call? = null,
    /** How many calls (a conference counts as one). */
    val callCount: Int = 0,
)
