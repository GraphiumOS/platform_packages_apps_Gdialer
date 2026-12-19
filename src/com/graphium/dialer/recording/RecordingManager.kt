package com.graphium.dialer.recording

import android.app.Service
import android.content.Context
import android.content.Intent
import android.telecom.Call
import com.chiller3.bcr.Permissions
import com.chiller3.bcr.RecorderController
import com.chiller3.bcr.output.OutputFile
import com.graphium.dialer.service.MyInCallService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Gdialer's call recording, which is BCR's (bcr/, RecorderController): its rules, formats,
 * output directory, notifications and settings. This connects it to Gdialer's in-call service,
 * call screen, call notification and call log.
 */
object RecordingManager {
    private var controller: RecorderController? = null

    @Volatile
    private var microphoneNeeded = false

    private val _changes = MutableStateFlow(0)
    /** Changes whenever a call's recording state may have changed: for the call screen. */
    val recording: StateFlow<Int> = _changes

    fun attach(service: MyInCallService) {
        controller = RecorderController(object : RecorderController.Host {
            override val service: Service get() = service

            override fun onMicrophoneNeeded(needed: Boolean) {
                microphoneNeeded = needed
                service.refreshForeground()
            }

            override fun onRecordingStateChanged() {
                _changes.value++
                service.refreshForeground()
            }

            override fun onRecordingSaved(
                callInfo: RecorderController.CallInfo,
                file: OutputFile,
                additionalFiles: List<OutputFile>,
            ) {
                RecordingStore.add(service, callInfo, file, additionalFiles)
            }
        })
    }

    fun detach() {
        controller = null
        microphoneNeeded = false
    }

    fun onCallAdded(call: Call) = controller?.onCallAdded(call)

    fun onCallRemoved(call: Call) = controller?.onCallRemoved(call)

    /** BCR's notification actions (pause, resume, keep, delete). */
    fun handleIntent(intent: Intent?): Boolean = controller?.handleIntent(intent) == true

    fun isRecording(call: Call?) = controller?.isRecording(call) == true

    /** Recording or paused, and how much is recorded; null if the call is not being recorded. */
    fun status(call: Call?): RecorderController.Status? = controller?.status(call)

    /** The call screen's record button. */
    fun toggle(call: Call): Boolean = controller?.toggle(call) == true

    /** The in-call service must be a microphone foreground service while recorders run. */
    fun needsMicrophone() = microphoneNeeded

    /** BCR's required permissions: microphone and notifications. */
    fun canRecord(context: Context) = Permissions.haveRequired(context)

    val requiredPermissions: Array<String> get() = Permissions.REQUIRED
}
