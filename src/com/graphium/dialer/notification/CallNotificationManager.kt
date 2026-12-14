package com.graphium.dialer.notification

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.Service
import android.content.pm.ServiceInfo
import android.app.NotificationManager
import android.app.NotificationManager.IMPORTANCE_DEFAULT
import android.app.NotificationManager.IMPORTANCE_HIGH
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.graphium.dialer.R
import com.graphium.dialer.service.CallManager
import com.graphium.dialer.recording.RecordingManager
import com.graphium.dialer.ui.activity.CallScreenActivity
import com.graphium.dialer.util.ACTION_ACCEPT_CALL
import com.graphium.dialer.util.ACTON_REJECT_CALL
import com.graphium.dialer.receiver.CallActionReceiver
import android.telecom.CallAudioState
import com.graphium.dialer.util.ACTION_MUTE_CALL
import com.graphium.dialer.util.ACTION_SPEAKER_CALL
import com.graphium.dialer.util.ContactHelper.getCallContact
import com.graphium.dialer.util.getStateCompat
import com.graphium.dialer.util.isConference

class CallNotificationManager(private val context: Context) {
    companion object {
        private const val CALL_NOTIFICATION_ID = 42

        // Read by the Dynamic Island in SystemUI (CallIslandSource); keep in sync
        const val EXTRA_ISLAND_MUTE_INTENT = "com.graphium.dialer.extra.MUTE_INTENT"
        const val EXTRA_ISLAND_SPEAKER_INTENT = "com.graphium.dialer.extra.SPEAKER_INTENT"
        const val EXTRA_ISLAND_IS_MUTED = "com.graphium.dialer.extra.IS_MUTED"
        const val EXTRA_ISLAND_IS_SPEAKER = "com.graphium.dialer.extra.IS_SPEAKER"
        private const val ACCEPT_CALL_CODE = 0
        private const val DECLINE_CALL_CODE = 1
    }

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val callContactAvatarHelper = CallContactAvatarHelper(context)

    @SuppressLint("NewApi")
    fun setupNotification() {
        val uiState = CallManager.uiState.value
        val primaryCall = uiState.primaryCall ?: run {
            cancelNotification()
            return
        }

        val callState = uiState.callState
        if (callState == Call.STATE_DISCONNECTED && uiState.secondaryCall == null) {
            cancelNotification()
            return
        }
        val callerName: String
        val baseContentText: String
        val contactAvatarUri: String

        if (uiState.isConference) {
            callerName = "Conference Call"
            contactAvatarUri = ""
            baseContentText = uiState.conferenceParticipants.joinToString { p ->
                getCallContact(context.applicationContext, p).name
            }.ifEmpty { "Active" }
        } else {
            val contact = getCallContact(context.applicationContext, primaryCall)
            callerName = contact.name.ifEmpty { context.getString(R.string.unknown_caller) }
            contactAvatarUri = contact.photoUri
            baseContentText = when (callState) {
                Call.STATE_RINGING -> context.getString(R.string.call_state_incoming)
                Call.STATE_DIALING -> context.getString(R.string.call_state_dialing)
                Call.STATE_HOLDING -> context.getString(R.string.call_state_on_hold)
                Call.STATE_DISCONNECTED -> context.getString(R.string.call_state_ended)
                Call.STATE_DISCONNECTING -> context.getString(R.string.call_state_disconnecting)
                Call.STATE_ACTIVE -> contact.numberLabel.ifEmpty { context.getString(R.string.call_state_active) }
                    .let { if (RecordingManager.isRecording(primaryCall)) context.getString(R.string.call_state_recording, it) else it }
                else -> context.getString(R.string.call_state_ongoing)
            }
        }

        // More than one call: the other one too ("Alice · Bob (On hold)").
        val contentText = uiState.secondaryCall?.let { other ->
            val otherName = if (other.isConference()) {
                "Conference Call"
            } else {
                getCallContact(context.applicationContext, other).name
                    .ifEmpty { context.getString(R.string.unknown_caller) }
            }
            val otherState = when (other.getStateCompat()) {
                Call.STATE_RINGING -> context.getString(R.string.call_state_incoming)
                Call.STATE_DIALING, Call.STATE_CONNECTING -> context.getString(R.string.call_state_dialing)
                Call.STATE_HOLDING -> context.getString(R.string.call_state_on_hold)
                else -> context.getString(R.string.call_state_active)
            }
            "$baseContentText · $otherName ($otherState)"
        } ?: baseContentText

        val callContactForAvatar = com.graphium.dialer.model.CallContact(callerName, contactAvatarUri, "", "")
        val callContactAvatar = callContactAvatarHelper.getCallContactAvatar(callContactForAvatar)
        
        // The call screen already shows the call: no heads-up or full-screen intent on top of it.
        val screenVisible = CallScreenActivity.isVisible
        val isHighPriority = callState == Call.STATE_RINGING && !screenVisible
        val channelId = if (isHighPriority) "simple_dialer_call_high_priority" else "simple_dialer_call"
        createNotificationChannel(isHighPriority, channelId)

        val openAppIntent = CallScreenActivity.getStartIntent(context)
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val acceptCallIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTION_ACCEPT_CALL
        }
        val acceptPendingIntent = PendingIntent.getBroadcast(
            context,
            ACCEPT_CALL_CODE,
            acceptCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineCallIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTON_REJECT_CALL
        }
        val declinePendingIntent = PendingIntent.getBroadcast(
            context,
            DECLINE_CALL_CODE,
            declineCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteCallIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTION_MUTE_CALL
        }
        val mutePendingIntent = PendingIntent.getBroadcast(
            context,
            3,
            muteCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val speakerCallIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTION_SPEAKER_CALL
        }
        val speakerPendingIntent = PendingIntent.getBroadcast(
            context,
            4,
            speakerCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val collapsedView = RemoteViews(context.packageName, R.layout.call_notification).apply {
            setTextViewText(R.id.notification_caller_name, callerName)
            setTextViewText(R.id.notification_call_status, contentText)
            setViewVisibility(R.id.notification_accept_call, if (callState == Call.STATE_RINGING) View.VISIBLE else View.GONE)
            
            val isOngoing = callState != Call.STATE_RINGING && callState != Call.STATE_DISCONNECTED
            setViewVisibility(R.id.notification_mute, if (isOngoing) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.notification_speaker, if (isOngoing) View.VISIBLE else View.GONE)
            
            val isMuted = CallManager.uiState.value.isMuted
            setInt(R.id.notification_mute, "setColorFilter", if (isMuted) 0xFF6200EE.toInt() else 0xFF888888.toInt())
            
            val isSpeaker = CallManager.uiState.value.audioRoute == CallAudioState.ROUTE_SPEAKER
            setInt(R.id.notification_speaker, "setColorFilter", if (isSpeaker) 0xFF6200EE.toInt() else 0xFF888888.toInt())

            setOnClickPendingIntent(R.id.notification_decline_call, declinePendingIntent)
            setOnClickPendingIntent(R.id.notification_accept_call, acceptPendingIntent)
            setOnClickPendingIntent(R.id.notification_mute, mutePendingIntent)
            setOnClickPendingIntent(R.id.notification_speaker, speakerPendingIntent)

            if (callContactAvatar != null) {
                setImageViewBitmap(
                    R.id.notification_thumbnail,
                    callContactAvatarHelper.getCircularBitmap(callContactAvatar)
                )
            }
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val person = android.app.Person.Builder().setName(callerName).build()
            val style = when (callState) {
                Call.STATE_RINGING -> Notification.CallStyle.forIncomingCall(person, declinePendingIntent, acceptPendingIntent)
                else -> Notification.CallStyle.forOngoingCall(person, declinePendingIntent)
            }
            Notification.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_call_end)
                .setContentIntent(openAppPendingIntent)
                .setCategory(Notification.CATEGORY_CALL)
                .setCustomContentView(collapsedView)
                .setOngoing(true)
                .setAutoCancel(false)
                .setWhen(CallManager.getCallStartTime())
                .setUsesChronometer(callState == Call.STATE_ACTIVE)
                .setChannelId(channelId)
                .setStyle(style)
        } else {
            Notification.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_call_end)
                .setContentIntent(openAppPendingIntent)
                .setCategory(Notification.CATEGORY_CALL)
                .setCustomContentView(collapsedView)
                .setOngoing(true)
                .setAutoCancel(false)
                .setWhen(CallManager.getCallStartTime())
                .setUsesChronometer(callState == Call.STATE_ACTIVE)
                .setChannelId(channelId)
                .setStyle(Notification.DecoratedCustomViewStyle())
        }

        // Full-screen only for a ringing call, and only where the system shows it (locked or
        // screen off); an unlocked phone gets the heads-up instead.
        if (isHighPriority) {
            builder.setFullScreenIntent(openAppPendingIntent, true)
        }

        // For the system's Dynamic Island: the mute and speaker buttons of an ongoing call. They are
        // extras, not notification actions, so the notification shade does not show them twice.
        if (callState != Call.STATE_RINGING && callState != Call.STATE_DISCONNECTED) {
            builder.addExtras(Bundle().apply {
                putParcelable(EXTRA_ISLAND_MUTE_INTENT, mutePendingIntent)
                putParcelable(EXTRA_ISLAND_SPEAKER_INTENT, speakerPendingIntent)
                putBoolean(EXTRA_ISLAND_IS_MUTED, CallManager.uiState.value.isMuted)
                putBoolean(
                    EXTRA_ISLAND_IS_SPEAKER,
                    CallManager.uiState.value.audioRoute == CallAudioState.ROUTE_SPEAKER
                )
            })
        }

        val notification = builder.build()
        // it's rare but possible for the call state to change by now
        if (CallManager.getState() == callState) {
            if (context is Service) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        // Microphone too while a call is recorded: needed to capture the call
                        // audio when the call screen isn't in the foreground.
                        var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                        if (RecordingManager.needsMicrophone() && RecordingManager.canRecord(context)) {
                            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        }
                        context.startForeground(CALL_NOTIFICATION_ID, notification, types)
                    } else {
                        context.startForeground(CALL_NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    android.util.Log.w("CallNotificationManager", "startForeground failed, falling back to notify", e)
                    try {
                        notificationManager.notify(CALL_NOTIFICATION_ID, notification)
                    } catch (_: Exception) {
                    }
                }
            } else {
                try {
                    notificationManager.notify(CALL_NOTIFICATION_ID, notification)
                } catch (_: Exception) {
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun createNotificationChannel(isHighPriority: Boolean, channelId: String) {
        val name = context.getString(
            if (isHighPriority) R.string.channel_incoming_calls else R.string.channel_ongoing_calls)

        val importance = if (isHighPriority) IMPORTANCE_HIGH else IMPORTANCE_DEFAULT
        NotificationChannel(channelId, name, importance).apply {
            setSound(null, null)
            notificationManager.createNotificationChannel(this)
        }
    }

    fun cancelNotification() {
        val service = context as? Service
        if (service != null) {
            try {
                service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
            } catch (_: Exception) {
            }
        }
        try {
            notificationManager.cancel(CALL_NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }
}
