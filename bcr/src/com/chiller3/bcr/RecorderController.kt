/*
 * SPDX-FileCopyrightText: 2022-2026 Andrew Gunnerson
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.chiller3.bcr

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.util.Log
import androidx.annotation.StringRes
import com.chiller3.bcr.extension.threadIdCompat
import com.chiller3.bcr.output.OutputFile
import kotlin.random.Random

/**
 * BCR's RecorderInCallService, as a helper of Gdialer's own InCallService: Gdialer is the default
 * dialer, and an app has a single InCallService bound by Telecom for its calls. The recording
 * logic is BCR's, unchanged. The differences from RecorderInCallService:
 *
 * - The host service is Gdialer's, which is already a foreground service for the call; the
 *   recording notifications are posted, and [Host.onMicrophoneNeeded] asks the host to add the
 *   microphone foreground service type while recorders run.
 * - [toggle] records a call from the call screen's record button: pause/resume, keep a recording
 *   the rules would discard, or start one when recording is off or the rules ignore the call.
 * - [Host.onRecordingSaved] reports saved recordings, for Gdialer's call log.
 */
class RecorderController(private val host: Host) : RecorderThread.OnRecordingCompletedListener {
    interface Host {
        val service: Service

        /** Recorders are running: the host must be a microphone foreground service. */
        fun onMicrophoneNeeded(needed: Boolean)

        /** The recording state of a call changed: update the call screen. */
        fun onRecordingStateChanged()

        /** A recording was saved, with its additional files (metadata, log). */
        fun onRecordingSaved(callInfo: CallInfo, file: OutputFile, additionalFiles: List<OutputFile>)
    }

    /** What the call log needs to find a call's recording. */
    data class CallInfo(val creationTime: Long, val number: String, val incoming: Boolean)

    companion object {
        private val TAG = RecorderController::class.java.simpleName

        private const val PHONE_PACKAGE = "com.android.phone"

        private val ACTION_PAUSE = "${RecorderController::class.java.canonicalName}.pause"
        private val ACTION_RESUME = "${RecorderController::class.java.canonicalName}.resume"
        private val ACTION_RESTORE = "${RecorderController::class.java.canonicalName}.restore"
        private val ACTION_DELETE = "${RecorderController::class.java.canonicalName}.delete"
        private const val EXTRA_TOKEN = "token"
        private const val EXTRA_NOTIFICATION_ID = "notification_id"

        private val ACTIONS = setOf(ACTION_PAUSE, ACTION_RESUME, ACTION_RESTORE, ACTION_DELETE)
    }

    private val service get() = host.service
    private val handler = Handler(Looper.getMainLooper())
    private val notificationManager: NotificationManager =
        service.getSystemService(NotificationManager::class.java)
    private val prefs = Preferences(service)
    private val notifications = Notifications(service)

    /** Notification ID of the first recording. */
    private val foregroundNotificationId by lazy {
        prefs.nextNotificationId
    }

    private val notificationIdsToRecorders = HashMap<Int, RecorderThread>()

    private data class NotificationState(
        @StringRes val titleResId: Int,
        val message: String?,
        val actionsResIds: List<Int>,
    )

    private val allNotificationIds = HashMap<Int, NotificationState>()

    private val callsToRecorders = HashMap<Call, RecorderThread>()

    private val recordersToCallInfo = HashMap<RecorderThread, CallInfo>()
    /** The contact's name, or the number, of each recording: shown in its notifications. */
    private val recordersToSubject = HashMap<RecorderThread, String>()

    /** See RecorderInCallService: the host service is exported. */
    private val token = Random.nextBytes(128)

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            handleStateChange(call, state)
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            super.onDetailsChanged(call, details)
            handleDetailsChange(call, details)
            handleStateChange(call, null)
        }

        override fun onCallDestroyed(call: Call) {
            super.onCallDestroyed(call)
            requestStopRecording(call)
        }
    }

    private fun createActionIntent(notificationId: Int, action: String): Intent =
        Intent(service, service::class.java).apply {
            this.action = action
            data = Uri.fromParts("notification", notificationId.toString(), null)
            putExtra(EXTRA_TOKEN, token)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }

    /**
     * Notification actions for pausing, resuming, keeping and deleting, from the host's
     * onStartCommand. Returns false if [intent] isn't one of them.
     */
    fun handleIntent(intent: Intent?): Boolean {
        if (intent?.action !in ACTIONS) return false
        try {
            val receivedToken = intent?.getByteArrayExtra(EXTRA_TOKEN)
            if (!receivedToken.contentEquals(token)) {
                throw IllegalArgumentException("Invalid token")
            }

            val notificationId = intent?.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
            if (notificationId == -1) {
                throw IllegalArgumentException("Invalid notification ID")
            }

            when (val action = intent?.action) {
                ACTION_PAUSE, ACTION_RESUME -> {
                    notificationIdsToRecorders[notificationId]?.isPaused = action == ACTION_PAUSE
                }
                ACTION_RESTORE, ACTION_DELETE -> {
                    notificationIdsToRecorders[notificationId]?.keepRecording =
                        if (action == ACTION_RESTORE) {
                            RecorderThread.KeepState.KEEP
                        } else {
                            RecorderThread.KeepState.DISCARD
                        }
                }
            }
            updateForegroundState()
            host.onRecordingStateChanged()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to handle intent: $intent", e)
        }
        return true
    }

    fun onCallAdded(call: Call) {
        call.registerCallback(callback)
        handleStateChange(call, null)
    }

    fun onCallRemoved(call: Call) {
        requestStopRecording(call)
    }

    /** Whether [call] is being recorded: a recorder runs, isn't paused and will be kept. */
    fun isRecording(call: Call?): Boolean {
        val recorder = callsToRecorders[call ?: return false] ?: return false
        return !recorder.isPaused && recorder.keepRecording != RecorderThread.KeepState.DISCARD
    }

    /** A call's recording as the call screen shows it. */
    data class Status(val paused: Boolean, val onHold: Boolean, val recordedMs: Long)

    /** The recording of [call]; null while nothing is recorded or the recording is to be discarded. */
    fun status(call: Call?): Status? {
        val recorder = callsToRecorders[call ?: return null] ?: return null
        if (recorder.keepRecording == RecorderThread.KeepState.DISCARD) return null
        return Status(recorder.isPaused, recorder.isHolding, recorder.recordedMs)
    }

    fun hasRecorders() = notificationIdsToRecorders.isNotEmpty()

    /**
     * The call screen's record button. Recording: pause. Paused or to be discarded: resume and
     * keep. Not recorded (recording off, or the rules ignore the call): record it and keep it.
     * Returns whether [call] is being recorded afterwards.
     */
    fun toggle(call: Call): Boolean {
        val recorder = callsToRecorders[call]
        if (recorder == null) {
            startRecording(call, manual = true)
        } else if (isRecording(call)) {
            recorder.isPaused = true
        } else {
            recorder.isPaused = false
            recorder.keepRecording = RecorderThread.KeepState.KEEP
        }
        updateForegroundState()
        host.onRecordingStateChanged()
        return isRecording(call)
    }

    private fun handleStateChange(call: Call, state: Int?) {
        val callState = state ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            call.details.state
        } else {
            @Suppress("DEPRECATION")
            call.state
        }

        if (call.parent != null) {
            Log.v(TAG, "Ignoring state change of conference call child")
        } else if (callState == Call.STATE_ACTIVE || (prefs.recordDialingState && callState == Call.STATE_DIALING)) {
            startRecording(call, manual = false)
        } else if (callState == Call.STATE_DISCONNECTING || callState == Call.STATE_DISCONNECTED) {
            requestStopRecording(call)
        }

        callsToRecorders[call]?.isHolding = callState == Call.STATE_HOLDING
        host.onRecordingStateChanged()
    }

    private fun startRecording(call: Call, manual: Boolean) {
        if (!manual && !prefs.isCallRecordingEnabled) {
            Log.v(TAG, "Call recording is disabled")
        } else if (!Permissions.haveRequired(service)) {
            Log.v(TAG, "Required permissions have not been granted")
        } else if (!callsToRecorders.containsKey(call)) {
            val callPackage = call.details.accountHandle?.componentName?.packageName
            if (!manual && callPackage != PHONE_PACKAGE && !prefs.recordTelecomApps) {
                Log.w(TAG, "Ignoring call associated with package: $callPackage")
                return
            }

            val recorder = try {
                RecorderThread(service, this, call)
            } catch (e: Exception) {
                notifications.notifyRecordingFailure(e.message, null, emptyList())
                throw e
            }
            if (manual) {
                // Recorded because the user asked: kept, without evaluating the record rules.
                recorder.keepRecording = RecorderThread.KeepState.KEEP
            }
            callsToRecorders[call] = recorder
            recordersToCallInfo[recorder] = CallInfo(
                call.details.creationTimeMillis,
                call.details.handle?.schemeSpecificPart.orEmpty(),
                call.details.callDirection == Call.Details.DIRECTION_INCOMING,
            )
            recordersToSubject[recorder] = subjectOf(call.details.handle?.schemeSpecificPart.orEmpty())

            val notificationId = if (notificationIdsToRecorders.isEmpty()) {
                foregroundNotificationId
            } else {
                prefs.nextNotificationId
            }
            notificationIdsToRecorders[notificationId] = recorder

            // The microphone foreground service type must be in place before capturing starts.
            host.onMicrophoneNeeded(true)
            updateForegroundState()
            recorder.start()
        }
    }

    private fun requestStopRecording(call: Call) {
        call.unregisterCallback(callback)

        val recorder = callsToRecorders[call]
        if (recorder != null) {
            recorder.cancel()
            callsToRecorders.remove(call)
        }
        host.onRecordingStateChanged()
    }

    private fun handleDetailsChange(call: Call, details: Call.Details) {
        val parentCall = call.parent
        val recorder = if (parentCall != null) {
            callsToRecorders[parentCall]
        } else {
            callsToRecorders[call]
        }

        recorder?.onCallDetailsChanged(call, details)
    }

    /** BCR's notifications for the running recorders; posted, the host is in the foreground. */
    private fun updateForegroundState() {
        if (notificationIdsToRecorders.isEmpty()) {
            for (notificationId in allNotificationIds.keys) {
                notificationManager.cancel(notificationId)
            }
            allNotificationIds.clear()
            host.onMicrophoneNeeded(false)
        } else {
            for (notificationId in allNotificationIds.keys.minus(notificationIdsToRecorders.keys)) {
                if (notificationId != foregroundNotificationId) {
                    notificationManager.cancel(notificationId)
                }
                allNotificationIds.remove(notificationId)
            }

            if (foregroundNotificationId !in notificationIdsToRecorders) {
                val iterator = notificationIdsToRecorders.iterator()
                val (notificationId, recorder) = iterator.next()
                iterator.remove()
                notificationManager.cancel(notificationId)
                allNotificationIds.remove(notificationId)
                notificationIdsToRecorders[foregroundNotificationId] = recorder
            }

            for ((notificationId, recorder) in notificationIdsToRecorders) {
                val titleResId: Int
                val actionResIds = mutableListOf<Int>()
                val actionIntents = mutableListOf<Intent>()
                val canShowDelete: Boolean

                when (recorder.state) {
                    RecorderThread.State.NOT_STARTED -> {
                        titleResId = R.string.notification_recording_initializing
                        canShowDelete = true
                    }
                    RecorderThread.State.RECORDING -> {
                        if (recorder.isHolding) {
                            titleResId = R.string.notification_recording_on_hold
                        } else if (recorder.isPaused) {
                            titleResId = R.string.notification_recording_paused
                            actionResIds.add(R.string.notification_action_resume)
                            actionIntents.add(createActionIntent(notificationId, ACTION_RESUME))
                        } else {
                            titleResId = R.string.notification_recording_in_progress
                            actionResIds.add(R.string.notification_action_pause)
                            actionIntents.add(createActionIntent(notificationId, ACTION_PAUSE))
                        }
                        canShowDelete = true
                    }
                    RecorderThread.State.FINALIZING, RecorderThread.State.COMPLETED -> {
                        titleResId = R.string.notification_recording_finalizing
                        canShowDelete = false
                    }
                }

                val message = StringBuilder(recorder.outputPath.unredacted)

                if (canShowDelete) {
                    recorder.keepRecording?.let {
                        when (it) {
                            RecorderThread.KeepState.KEEP -> {
                                actionResIds.add(R.string.notification_action_delete)
                                actionIntents.add(createActionIntent(notificationId, ACTION_DELETE))
                            }
                            RecorderThread.KeepState.DISCARD -> {
                                message.append("\n\n")
                                message.append(service.getString(R.string.notification_message_delete_at_end))
                                actionResIds.add(R.string.notification_action_restore)
                                actionIntents.add(createActionIntent(notificationId, ACTION_RESTORE))
                            }
                            RecorderThread.KeepState.DISCARD_TOO_SHORT -> {
                                val minDuration = prefs.minDuration
                                message.append("\n\n")
                                message.append(service.resources.getQuantityString(
                                    R.plurals.notification_message_delete_at_end_too_short,
                                    minDuration,
                                    minDuration,
                                ))
                                actionResIds.add(R.string.notification_action_restore)
                                actionIntents.add(createActionIntent(notificationId, ACTION_RESTORE))
                            }
                        }
                    }
                }

                val state = NotificationState(
                    titleResId,
                    message.toString(),
                    actionResIds,
                )
                if (state == allNotificationIds[notificationId]) {
                    continue
                }

                val notification = notifications.createPersistentNotification(
                    state.titleResId,
                    state.message,
                    state.actionsResIds.zip(actionIntents),
                    recordersToSubject[recorder],
                )

                notificationManager.notify(notificationId, notification)
                allNotificationIds[notificationId] = state
            }

            notifications.vibrateIfEnabled(notifications.recordingChannelId())
        }
    }

    /** The saved contact's name for [number], else the number itself ("" for hidden numbers). */
    private fun subjectOf(number: String): String {
        if (number.isBlank()) return ""
        try {
            service.contentResolver.query(
                android.net.Uri.withAppendedPath(
                    android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    android.net.Uri.encode(number)),
                arrayOf(android.provider.ContactsContract.PhoneLookup.DISPLAY_NAME),
                null, null, null,
            )?.use {
                if (it.moveToFirst()) {
                    it.getString(0)?.takeIf { name -> name.isNotBlank() }?.let { name -> return name }
                }
            }
        } catch (e: Exception) {
            // Contacts can't be read (before the first unlock, or no permission): the number.
        }
        return number
    }

    private fun onRecorderExited(recorder: RecorderThread) {
        val call = callsToRecorders.entries.find { it.value === recorder }?.key
        if (call != null) {
            Log.w(TAG, "$recorder exited before cancellation")
            callsToRecorders.remove(call)
            requestStopRecording(call)
        }

        notificationIdsToRecorders.entries.removeIf { it.value === recorder }

        updateForegroundState()
        host.onRecordingStateChanged()
    }

    override fun onRecordingStateChanged(thread: RecorderThread) {
        handler.post {
            updateForegroundState()
            host.onRecordingStateChanged()
        }
    }

    override fun onRecordingCompleted(
        thread: RecorderThread,
        file: OutputFile?,
        additionalFiles: List<OutputFile>,
        status: RecorderThread.Status,
    ) {
        Log.i(TAG, "Recording completed: ${thread.threadIdCompat}: ${file?.redacted}: $status")
        handler.post {
            val callInfo = recordersToCallInfo.remove(thread)
            val subject = recordersToSubject.remove(thread)
            onRecorderExited(thread)

            val firstMoveError = file?.moveError
                ?: additionalFiles.firstNotNullOfOrNull { it.moveError }
            if (firstMoveError != null) {
                notifications.notifyMoveFailure(firstMoveError.localizedMessage)
            }

            when (status) {
                RecorderThread.Status.Succeeded -> {
                    notifications.notifyRecordingSuccess(file!!, additionalFiles, subject)
                    if (callInfo != null) host.onRecordingSaved(callInfo, file, additionalFiles)
                }
                is RecorderThread.Status.Failed -> {
                    val message = buildString {
                        when (status.component) {
                            is RecorderThread.FailureComponent.AndroidMedia -> {
                                val frame = status.component.stackFrame
                                append(service.getString(R.string.notification_internal_android_error,
                                    "${frame.className}.${frame.methodName}"))
                            }
                            RecorderThread.FailureComponent.Other -> {}
                        }

                        status.exception?.localizedMessage?.let {
                            if (isNotEmpty()) {
                                append("\n\n")
                            }
                            append(it)
                        }
                    }

                    notifications.notifyRecordingFailure(message, file, additionalFiles)
                }
                is RecorderThread.Status.Discarded -> {
                    when (status.reason) {
                        RecorderThread.DiscardReason.Intentional -> {}
                        is RecorderThread.DiscardReason.Silence -> {
                            notifications.notifyRecordingPureSilence(status.reason.callPackage)
                        }
                    }
                }
                RecorderThread.Status.Cancelled -> {}
            }
        }
    }
}
