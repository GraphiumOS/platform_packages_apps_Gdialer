package com.graphium.dialer.service

import android.telecom.Call

sealed class PhoneState
object NoCall : PhoneState()
data class SingleCall(val call: Call) : PhoneState()
/**
 * Two or more calls. [active] is the call the UI is about (the incoming one if a call is
 * ringing, then an outgoing one being placed, then the active call); [onHold] is the next
 * most important of the others, shown as the secondary call.
 */
data class TwoCalls(val active: Call, val onHold: Call, val others: List<Call> = emptyList()) : PhoneState()
//data class ConferenceCall(val conference: Call, val secondCall: Call? = null) : PhoneState()
