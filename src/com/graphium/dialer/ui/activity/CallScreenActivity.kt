package com.graphium.dialer.ui.activity

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.text.format.DateUtils
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddIcCall
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chiller3.bcr.Preferences
import com.graphium.dialer.R
import com.graphium.dialer.model.AudioRoute
import com.graphium.dialer.model.CallContact
import com.graphium.dialer.notes.CallNotesStore
import com.graphium.dialer.recording.RecordingManager
import com.graphium.dialer.service.CallManager
import com.graphium.dialer.service.CallUiState
import com.graphium.dialer.ui.components.DialerAvatar
import com.graphium.dialer.ui.components.DialerGradientBackground
import com.graphium.dialer.ui.components.rememberContactImageBitmap
import com.graphium.dialer.ui.components.segmentedCardShape
import com.graphium.dialer.ui.theme.DialerPrefs
import com.graphium.dialer.ui.theme.GraphiumDialerTheme
import com.graphium.dialer.util.ContactHelper.getCallContact
import com.graphium.dialer.util.getStateCompat
import com.graphium.dialer.util.isConference
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val AnswerGreen = Color(0xFF2E7D32)
private val DeclineRed = Color(0xFFD32F2F)
private val RecordCrimson = Color(0xFFE53935)

class CallScreenActivity : AppCompatActivity() {

    private var proximityWakeLock: PowerManager.WakeLock? = null
    private var resumeTick by mutableIntStateOf(0)

    private val recordingPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.all { it }) toggleRecording()
    }

    override fun onStart() {
        super.onStart()
        isVisible = true
        (CallManager.getService() as? com.graphium.dialer.service.MyInCallService)?.refreshForeground()
    }

    override fun onStop() {
        super.onStop()
        isVisible = false
        disableProximitySensor()
        (CallManager.getService() as? com.graphium.dialer.service.MyInCallService)?.refreshForeground()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resumeTick++
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }

    override fun onDestroy() {
        super.onDestroy()
        disableProximitySensor()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        enableEdgeToEdge()

        setContent {
            val currentTick = resumeTick
            val uiState by CallManager.uiState.collectAsState()
            LaunchedEffect(uiState.isIncoming, uiState.primaryCall, uiState.audioRoute) {
                val shouldHoldProximity = uiState.primaryCall != null &&
                    !uiState.isIncoming &&
                    uiState.audioRoute == CallAudioState.ROUTE_EARPIECE
                if (shouldHoldProximity) {
                    // Wait 2 s so the screen does not go dark right after dialing.
                    // The effect restarts when the state changes, which cancels the wait.
                    kotlinx.coroutines.delay(PROXIMITY_DELAY_MS)
                    enableProximitySensor()
                } else {
                    disableProximitySensor()
                }
            }
            val callStyle = remember(currentTick) { DialerPrefs.getCallStyle(this) }
            val incomingControls = remember(currentTick) { DialerPrefs.getIncomingControls(this) }
            val blurValue = remember(currentTick) { DialerPrefs.getBlurValue(this) }
            val themeMode = remember(currentTick) {
                if (callStyle == DialerPrefs.STYLE_DARK) DialerPrefs.THEME_AMOLED
                else DialerPrefs.getTheme(this)
            }
            val dynamicColor = remember(currentTick) { DialerPrefs.isDynamicColor(this) }

            GraphiumDialerTheme(
                themePref = themeMode,
                dynamicColor = dynamicColor,
            ) {
                CallScreenContent(
                    callStyle = callStyle,
                    incomingControls = incomingControls,
                    blurValue = blurValue,
                    onToggleMute = { toggleMute() },
                    onToggleRecording = { toggleRecording() },
                    onAddCall = {
                        startActivity(
                            Intent(this, DialerActivity::class.java).apply {
                                putExtra("EXTRA_FROM_CALL_SCREEN", true)
                            },
                        )
                    },
                    onCallEnded = { finish() },
                )
            }
        }
    }

    private fun toggleRecording() {
        val call = CallManager.uiState.value.primaryCall ?: return
        if (!RecordingManager.canRecord(this)) {
            recordingPermissions.launch(RecordingManager.requiredPermissions)
            return
        }
        RecordingManager.toggle(call)
    }

    fun toggleMute() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.isMicrophoneMute = !audioManager.isMicrophoneMute
        CallManager.setMute(audioManager.isMicrophoneMute)
    }

    private fun enableProximitySensor() {
        if (proximityWakeLock == null || proximityWakeLock?.isHeld == false) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            proximityWakeLock = powerManager.newWakeLock(
                PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                "com.graphium.dialer:proximity_wake_lock",
            )
            proximityWakeLock?.acquire(60 * 60 * 1000L)
        }
    }

    private fun disableProximitySensor() {
        if (proximityWakeLock?.isHeld == true) {
            proximityWakeLock?.release()
        }
    }

    companion object {
        const val PREFS_NAME = "dialer_prefs"
        private const val PROXIMITY_DELAY_MS = 2000L

        /** The call screen is on screen: the call notification must not also pop up. */
        @Volatile
        var isVisible = false
            private set

        fun getStartIntent(context: Context): Intent {
            return Intent(context, CallScreenActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@SuppressLint("NewApi")
@Composable
private fun CallScreenContent(
    callStyle: Int,
    incomingControls: Int,
    blurValue: Int,
    onToggleMute: () -> Unit,
    onToggleRecording: () -> Unit,
    onAddCall: () -> Unit,
    onCallEnded: () -> Unit,
) {
    val context = LocalContext.current
    val uiState by CallManager.uiState.collectAsState()
    val recordingTick by RecordingManager.recording.collectAsState()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showKeypad by remember { mutableStateOf(false) }
    var dtmfDigits by remember { mutableStateOf("") }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showReplySheet by remember { mutableStateOf(false) }
    var showCustomReplyDialog by remember { mutableStateOf(false) }
    var showNoteSheet by remember { mutableStateOf(false) }

    val primaryCall = uiState.primaryCall
    LaunchedEffect(primaryCall) {
        if (primaryCall == null) {
            onCallEnded()
        }
    }

    // 1-second aligned clock for live call duration & recording duration pill
    LaunchedEffect(primaryCall, uiState.isActive, recordingTick) {
        while (primaryCall != null) {
            nowMs = System.currentTimeMillis()
            val wait = 1000L - (nowMs % 1000L)
            delay(wait.coerceAtLeast(100L))
        }
    }

    if (primaryCall == null) return

    val contact = remember(primaryCall, uiState.isConference, uiState.conferenceParticipants) {
        if (uiState.isConference) {
            CallContact(
                name = "Conference Call",
                photoUri = "",
                number = "",
                numberLabel = uiState.conferenceParticipants.joinToString { p ->
                    getCallContact(context.applicationContext, p).name
                },
            )
        } else {
            getCallContact(context.applicationContext, primaryCall)
        }
    }

    val photoBitmap = rememberContactImageBitmap(contact.photoUri.takeIf { it.isNotEmpty() })
    val isPhotoStyle = callStyle == DialerPrefs.STYLE_PHOTO && photoBitmap != null
    val isDarkStyle = callStyle == DialerPrefs.STYLE_DARK
    val onDarkBackdrop = isPhotoStyle || isDarkStyle

    val titleColor = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSurface
    val subtitleColor = if (onDarkBackdrop) {
        Color.White.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val isConnected = primaryCall.state == Call.STATE_ACTIVE || primaryCall.state == Call.STATE_HOLDING
    val startTime = CallManager.getCallStartTime()

    val statusText = remember(uiState.callState, uiState.isActive, uiState.isConference, nowMs, startTime, contact.numberLabel) {
        if (startTime > 0 && uiState.isActive) {
            val elapsed = ((nowMs - startTime) / 1000L).coerceAtLeast(0L).toInt()
            val formatted = String.format(Locale.getDefault(), "%02d:%02d", elapsed / 60, elapsed % 60)
            if (uiState.isConference && contact.numberLabel.isNotBlank()) {
                "$formatted · ${contact.numberLabel}"
            } else {
                formatted
            }
        } else if (uiState.isConference) {
            if (contact.numberLabel.isNotBlank()) "Conference Call · ${contact.numberLabel}"
            else "Conference Call"
        } else {
            when (primaryCall.state) {
                Call.STATE_HOLDING -> context.getString(R.string.call_state_on_hold)
                Call.STATE_DIALING -> context.getString(R.string.call_state_dialing)
                Call.STATE_RINGING -> context.getString(R.string.call_state_incoming)
                Call.STATE_CONNECTING -> "Connecting…"
                else -> ""
            }
        }
    }

    val recordingIndicatorMode = remember(recordingTick) {
        runCatching { Preferences(context).recordingIndicator }.getOrDefault(Preferences.INDICATOR_PILL)
    }
    val recordingStatus = remember(primaryCall, recordingTick, nowMs) {
        RecordingManager.status(primaryCall)
    }
    val showRecordingPill = recordingIndicatorMode != Preferences.INDICATOR_NOTIFICATION && recordingStatus != null

    val isMuted = CallManager.getService()?.callAudioState?.isMuted ?: uiState.isMuted
    val isOnHold = primaryCall.state == Call.STATE_HOLDING
    val isRecordingActive = RecordingManager.isRecording(primaryCall)

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Background layer according to call screen style
        when {
            isPhotoStyle && photoBitmap != null -> {
                val blurDp = blurValue.dp
                Image(
                    bitmap = photoBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(if (blurValue > 0) 1.15f else 1f)
                        .then(if (blurValue > 0) Modifier.blur(blurDp) else Modifier),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.48f),
                                    Color.Black.copy(alpha = 0.34f),
                                    Color.Black.copy(alpha = 0.72f),
                                ),
                            ),
                        ),
                )
            }
            isDarkStyle -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                )
            }
            else -> {
                DialerGradientBackground(modifier = Modifier.fillMaxSize()) {}
            }
        }

        // 2. Main Foreground Column
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Secondary call banner (if another call exists)
            val secondary = uiState.secondaryCall
            AnimatedVisibility(visible = secondary != null) {
                if (secondary != null) {
                    val secondaryName = remember(secondary) {
                        if (secondary.isConference()) "Conference Call"
                        else getCallContact(context.applicationContext, secondary).name
                            .ifEmpty { context.getString(R.string.unknown_caller) }
                    }
                    val secondaryLabel = when (secondary.getStateCompat()) {
                        Call.STATE_RINGING -> stringResource(R.string.call_state_incoming)
                        Call.STATE_DIALING, Call.STATE_CONNECTING -> stringResource(R.string.call_state_dialing)
                        Call.STATE_HOLDING -> stringResource(R.string.call_state_on_hold)
                        else -> stringResource(R.string.call_state_active)
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (onDarkBackdrop) Color.White.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(
                            1.dp,
                            if (onDarkBackdrop) Color.White.copy(alpha = 0.24f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .combinedClickable(
                                onClick = { if (uiState.canSwap) CallManager.swap() },
                                onLongClick = {
                                    if (secondary.getStateCompat() == Call.STATE_HOLDING) {
                                        CallManager.endSecondaryCall()
                                    }
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapCalls,
                                contentDescription = null,
                                tint = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "$secondaryName · $secondaryLabel",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (showKeypad) 6.dp else 24.dp))

            // Contact Avatar (shown in Plain / Dark style or when no photo)
            AnimatedVisibility(visible = !isPhotoStyle && !showKeypad) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DialerAvatar(
                        label = if (uiState.isConference) "C" else contact.name.ifBlank { contact.number },
                        photoUri = contact.photoUri.takeIf { it.isNotEmpty() && !uiState.isConference },
                        size = 112.dp,
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            // Caller Name
            Text(
                text = contact.name.ifBlank { contact.number.ifBlank { stringResource(R.string.unknown_caller) } },
                style = if (showKeypad) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            // Secondary phone number / label if name is different
            val subInfo = remember(contact) {
                buildString {
                    if (contact.number.isNotBlank() && contact.number != contact.name) {
                        append(contact.number)
                    }
                    if (contact.numberLabel.isNotBlank() && !uiState.isConference) {
                        if (isNotEmpty()) append(" · ")
                        append(contact.numberLabel)
                    }
                }
            }
            if (subInfo.isNotBlank() && !showKeypad) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subInfo,
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Live status / timer
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = subtitleColor,
                textAlign = TextAlign.Center,
            )

            // Live Recording pill + Add Note chip row
            if (showRecordingPill || (!uiState.isIncoming && isConnected)) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showRecordingPill && recordingStatus != null) {
                        val stopped = recordingStatus.paused || recordingStatus.onHold
                        val recLabel = stringResource(
                            when {
                                recordingStatus.onHold -> R.string.recording_on_hold
                                recordingStatus.paused -> R.string.recording_paused
                                else -> R.string.recording_pill
                            },
                        )
                        val recTime = DateUtils.formatElapsedTime(recordingStatus.recordedMs / 1000L)
                        val pulseTransition = rememberInfiniteTransition(label = "rec_pulse")
                        val dotAlpha by pulseTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = if (stopped) 1f else 0.3f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(700, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse,
                            ),
                            label = "dot_alpha",
                        )
                        Surface(
                            onClick = onToggleRecording,
                            shape = RoundedCornerShape(999.dp),
                            color = if (stopped) Color(0xFF424242) else RecordCrimson,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (stopped) Icons.Rounded.Pause else Icons.Rounded.FiberManualRecord,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = dotAlpha),
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.recording_pill_time, recLabel, recTime),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    if (!uiState.isIncoming && isConnected) {
                        Surface(
                            onClick = { showNoteSheet = true },
                            shape = RoundedCornerShape(999.dp),
                            color = if (onDarkBackdrop) Color.White.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            border = BorderStroke(
                                1.dp,
                                if (onDarkBackdrop) Color.White.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = null,
                                    tint = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.call_note),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // 3. Bottom Call Controls (Incoming vs Active)
            if (uiState.isIncoming) {
                IncomingCallControls(
                    useSlider = incomingControls == DialerPrefs.INCOMING_SLIDER,
                    onDarkBackdrop = onDarkBackdrop,
                    onAnswer = { CallManager.accept() },
                    onDecline = { CallManager.reject() },
                    onReply = { showReplySheet = true },
                )
            } else {
                ActiveCallControls(
                    uiState = uiState,
                    isConnected = isConnected,
                    isMuted = isMuted,
                    isOnHold = isOnHold,
                    isRecordingActive = isRecordingActive,
                    recordingStatus = recordingStatus,
                    showKeypad = showKeypad,
                    dtmfDigits = dtmfDigits,
                    onDarkBackdrop = onDarkBackdrop,
                    isDarkStyle = isDarkStyle,
                    onToggleMute = onToggleMute,
                    onToggleHold = { CallManager.toggleHold() },
                    onToggleRecording = onToggleRecording,
                    onToggleKeypad = { showKeypad = !showKeypad },
                    onDtmfDigit = { digit ->
                        dtmfDigits += digit
                        CallManager.keypad(digit)
                    },
                    onOpenAudioSheet = { showAudioSheet = true },
                    onAddCall = onAddCall,
                    onSwap = { CallManager.switchCall() },
                    onMerge = { CallManager.merge() },
                    onEndCall = { CallManager.reject() },
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    // Audio Route Bottom Sheet
    if (showAudioSheet) {
        val audioState = CallManager.getService()?.callAudioState
        if (audioState != null) {
            AudioRouteSheet(
                audioState = audioState,
                onSelectRoute = { route ->
                    CallManager.setAudioRoute(route)
                    showAudioSheet = false
                },
                onDismiss = { showAudioSheet = false },
            )
        } else {
            showAudioSheet = false
        }
    }

    // Quick Reply Bottom Sheet
    if (showReplySheet) {
        QuickReplySheet(
            onSelectMessage = { msg ->
                showReplySheet = false
                CallManager.rejectWithMessage(msg)
            },
            onCustomReply = {
                showReplySheet = false
                showCustomReplyDialog = true
            },
            onDismiss = { showReplySheet = false },
        )
    }

    // Custom Reply Dialog
    if (showCustomReplyDialog) {
        CustomReplyDialog(
            onSend = { text ->
                showCustomReplyDialog = false
                if (text.isNotBlank()) CallManager.rejectWithMessage(text.trim())
            },
            onDismiss = { showCustomReplyDialog = false },
        )
    }

    // Call Note Sheet
    if (showNoteSheet) {
        val connectedMs = primaryCall.details.connectTimeMillis
        val offsetSec = if (connectedMs > 0) ((System.currentTimeMillis() - connectedMs) / 1000L).coerceAtLeast(0L) else 0L
        val number = primaryCall.details.handle?.schemeSpecificPart ?: ""
        val callTime = primaryCall.details.creationTimeMillis
        val who = contact.name.ifBlank { number }

        CallNoteBottomSheet(
            callTime = callTime,
            number = number,
            who = who,
            offsetSec = offsetSec,
            onSave = { noteText ->
                CallNotesStore.add(
                    context.applicationContext,
                    callTime,
                    number,
                    offsetSec.toInt(),
                    noteText,
                )
                val formattedOffset = CallNotesStore.formatOffset(offsetSec)
                Toast.makeText(
                    context,
                    context.getString(R.string.call_note_saved, formattedOffset),
                    Toast.LENGTH_SHORT,
                ).show()
                showNoteSheet = false
            },
            onDismiss = { showNoteSheet = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IncomingCallControls(
    useSlider: Boolean,
    onDarkBackdrop: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onReply: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Message quick-reply pill
        Surface(
            onClick = onReply,
            shape = RoundedCornerShape(999.dp),
            color = if (onDarkBackdrop) Color.White.copy(alpha = 0.16f)
            else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (onDarkBackdrop) Color.White.copy(alpha = 0.24f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Message,
                    contentDescription = null,
                    tint = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.reply_with_message),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        if (useSlider) {
            SlideToAnswerPill(
                onDarkBackdrop = onDarkBackdrop,
                onAnswer = onAnswer,
                onDecline = onDecline,
            )
        } else {
            val pulse = rememberInfiniteTransition(label = "answer_pulse")
            val scale by pulse.animateFloat(
                initialValue = 1f,
                targetValue = 1.07f,
                animationSpec = infiniteRepeatable(
                    animation = tween(900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "answer_scale",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = DeclineRed,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .combinedClickable(
                                onClick = onDecline,
                                onLongClick = onReply,
                            ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.slide_decline),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.slide_decline),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        onClick = onAnswer,
                        shape = CircleShape,
                        color = AnswerGreen,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .size(76.dp)
                            .scale(scale),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = stringResource(R.string.slide_answer),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.slide_answer),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SlideToAnswerPill(
    onDarkBackdrop: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(78.dp),
        contentAlignment = Alignment.Center,
    ) {
        val trackWidthPx = with(density) { maxWidth.toPx() }
        val handleSizeDp = 64.dp
        val handleSizePx = with(density) { handleSizeDp.toPx() }
        val paddingPx = with(density) { 8.dp.toPx() }
        val maxDrag = ((trackWidthPx - handleSizePx) / 2f - paddingPx).coerceAtLeast(1f)
        val fraction = (dragOffset.value / maxDrag).coerceIn(-1f, 1f)

        val trackColor = when {
            fraction > 0.2f -> AnswerGreen.copy(alpha = 0.25f + 0.35f * fraction)
            fraction < -0.2f -> DeclineRed.copy(alpha = 0.25f + 0.35f * (-fraction))
            onDarkBackdrop -> Color.White.copy(alpha = 0.16f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = trackColor,
            border = BorderStroke(
                1.dp,
                if (onDarkBackdrop) Color.White.copy(alpha = 0.25f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            ),
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.alpha((1f - fraction.coerceAtLeast(0f)).coerceIn(0.25f, 1f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = stringResource(R.string.slide_decline),
                        tint = DeclineRed,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.slide_decline),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.alpha((1f + fraction.coerceAtMost(0f)).coerceIn(0.25f, 1f)),
                ) {
                    Text(
                        text = stringResource(R.string.slide_answer),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = stringResource(R.string.slide_answer),
                        tint = AnswerGreen,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        val handleColor by animateColorAsState(
            targetValue = when {
                fraction > 0.35f -> AnswerGreen
                fraction < -0.35f -> DeclineRed
                else -> MaterialTheme.colorScheme.primary
            },
            label = "handle_color",
        )

        Surface(
            shape = CircleShape,
            color = handleColor,
            shadowElevation = 6.dp,
            modifier = Modifier
                .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                .size(handleSizeDp)
                .pointerInput(maxDrag) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val current = dragOffset.value
                            when {
                                current >= maxDrag * 0.68f -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onAnswer()
                                }
                                current <= -maxDrag * 0.68f -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDecline()
                                }
                            }
                            scope.launch {
                                dragOffset.animateTo(
                                    0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragOffset.animateTo(0f) }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            scope.launch {
                                dragOffset.snapTo((dragOffset.value + dragAmount).coerceIn(-maxDrag, maxDrag))
                            }
                        },
                    )
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PhoneInTalk,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun ActiveCallControls(
    uiState: CallUiState,
    isConnected: Boolean,
    isMuted: Boolean,
    isOnHold: Boolean,
    isRecordingActive: Boolean,
    recordingStatus: com.chiller3.bcr.RecorderController.Status?,
    showKeypad: Boolean,
    dtmfDigits: String,
    onDarkBackdrop: Boolean,
    isDarkStyle: Boolean,
    onToggleMute: () -> Unit,
    onToggleHold: () -> Unit,
    onToggleRecording: () -> Unit,
    onToggleKeypad: () -> Unit,
    onDtmfDigit: (Char) -> Unit,
    onOpenAudioSheet: () -> Unit,
    onAddCall: () -> Unit,
    onSwap: () -> Unit,
    onMerge: () -> Unit,
    onEndCall: () -> Unit,
) {
    val cardColor = when {
        isDarkStyle -> Color(0xFF1C1C1E)
        onDarkBackdrop -> Color.Black.copy(alpha = 0.42f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val cardBorder = if (onDarkBackdrop) {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }

    val audioRoute = AudioRoute.fromRoute(uiState.audioRoute)
    val audioIcon = when (audioRoute) {
        AudioRoute.BLUETOOTH -> Icons.Rounded.BluetoothAudio
        AudioRoute.WIRED_HEADSET -> Icons.Rounded.Headset
        AudioRoute.SPEAKER -> Icons.Rounded.VolumeUp
        else -> Icons.Rounded.PhoneInTalk
    }
    val audioLabel = audioRoute?.let { stringResource(it.stringRes) } ?: "Audio"
    val isSpeaker = uiState.audioRoute == CallAudioState.ROUTE_SPEAKER

    val recordLabel = stringResource(
        when {
            recordingStatus == null -> R.string.record
            recordingStatus.paused -> R.string.recording_resume
            else -> R.string.recording_pause
        },
    )
    val recordIcon = when {
        recordingStatus == null -> Icons.Rounded.FiberManualRecord
        recordingStatus.paused -> Icons.Rounded.PlayArrow
        else -> Icons.Rounded.Pause
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = cardColor,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth(),
        ) {
            AnimatedContent(
                targetState = showKeypad,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                label = "call_dock_mode",
            ) { keypadOpen ->
                if (keypadOpen) {
                    InCallKeypadDock(
                        dtmfDigits = dtmfDigits,
                        onDarkBackdrop = onDarkBackdrop,
                        onDigit = onDtmfDigit,
                        onHide = onToggleKeypad,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            CallControlTile(
                                icon = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                label = "Mute",
                                active = isMuted,
                                onDarkBackdrop = onDarkBackdrop,
                                onClick = onToggleMute,
                                modifier = Modifier.weight(1f),
                            )
                            CallControlTile(
                                icon = Icons.Rounded.Dialpad,
                                label = "Keypad",
                                active = showKeypad,
                                onDarkBackdrop = onDarkBackdrop,
                                onClick = onToggleKeypad,
                                modifier = Modifier.weight(1f),
                            )
                            CallControlTile(
                                icon = audioIcon,
                                label = audioLabel,
                                active = isSpeaker || uiState.audioRoute == CallAudioState.ROUTE_BLUETOOTH,
                                onDarkBackdrop = onDarkBackdrop,
                                onClick = onOpenAudioSheet,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            CallControlTile(
                                icon = Icons.Rounded.Pause,
                                label = "Hold",
                                active = isOnHold,
                                onDarkBackdrop = onDarkBackdrop,
                                onClick = onToggleHold,
                                modifier = Modifier.weight(1f),
                            )
                            CallControlTile(
                                icon = recordIcon,
                                label = recordLabel,
                                active = isRecordingActive,
                                activeContainerColor = RecordCrimson,
                                activeContentColor = Color.White,
                                enabled = isConnected,
                                onDarkBackdrop = onDarkBackdrop,
                                onClick = onToggleRecording,
                                modifier = Modifier.weight(1f),
                            )
                            CallControlTile(
                                icon = Icons.Rounded.AddIcCall,
                                label = "Add call",
                                active = false,
                                onDarkBackdrop = onDarkBackdrop,
                                onClick = onAddCall,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (uiState.canSwap || uiState.canMerge) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                if (uiState.canSwap) {
                                    CallControlTile(
                                        icon = Icons.Rounded.SwapCalls,
                                        label = "Swap",
                                        active = false,
                                        onDarkBackdrop = onDarkBackdrop,
                                        onClick = onSwap,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (uiState.canMerge) {
                                    CallControlTile(
                                        icon = Icons.Rounded.CallMerge,
                                        label = "Merge",
                                        active = false,
                                        onDarkBackdrop = onDarkBackdrop,
                                        onClick = onMerge,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Prominent End Call Pill
        Surface(
            onClick = onEndCall,
            shape = RoundedCornerShape(999.dp),
            color = DeclineRed,
            shadowElevation = 6.dp,
            modifier = Modifier
                .width(148.dp)
                .height(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = stringResource(R.string.slide_decline),
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
private fun CallControlTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onDarkBackdrop: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeContainerColor: Color = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.primary,
    activeContentColor: Color = if (onDarkBackdrop) Color.Black else MaterialTheme.colorScheme.onPrimary,
) {
    val bgColor by animateColorAsState(
        targetValue = when {
            active -> activeContainerColor
            onDarkBackdrop -> Color.White.copy(alpha = 0.14f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "tile_bg",
    )
    val iconColor by animateColorAsState(
        targetValue = when {
            active -> activeContentColor
            onDarkBackdrop -> Color.White
            else -> MaterialTheme.colorScheme.onSurface
        },
        label = "tile_fg",
    )
    val labelColor = if (onDarkBackdrop) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = { if (enabled) onClick() },
            shape = if (active) RoundedCornerShape(22.dp) else CircleShape,
            color = bgColor,
            modifier = Modifier.size(62.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconColor,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private data class DtmfKey(val digit: Char, val letters: String)

private val InCallKeypadRows = listOf(
    listOf(DtmfKey('1', ""), DtmfKey('2', "ABC"), DtmfKey('3', "DEF")),
    listOf(DtmfKey('4', "GHI"), DtmfKey('5', "JKL"), DtmfKey('6', "MNO")),
    listOf(DtmfKey('7', "PQRS"), DtmfKey('8', "TUV"), DtmfKey('9', "WXYZ")),
    listOf(DtmfKey('*', ""), DtmfKey('0', "+"), DtmfKey('#', "")),
)

@Composable
private fun InCallKeypadDock(
    dtmfDigits: String,
    onDarkBackdrop: Boolean,
    onDigit: (Char) -> Unit,
    onHide: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val fg = if (onDarkBackdrop) Color.White else MaterialTheme.colorScheme.onSurface
    val subFg = if (onDarkBackdrop) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
    val keyBg = if (onDarkBackdrop) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // DTMF digits strip + hide keypad button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = dtmfDigits.ifEmpty { "Keypad" },
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                color = if (dtmfDigits.isEmpty()) subFg else fg,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            )
            Surface(
                onClick = onHide,
                shape = RoundedCornerShape(999.dp),
                color = keyBg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Hide keypad",
                        tint = fg,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Hide",
                        style = MaterialTheme.typography.labelMedium,
                        color = fg,
                    )
                }
            }
        }

        InCallKeypadRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { key ->
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDigit(key.digit)
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = keyBg,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = key.digit.toString(),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = fg,
                            )
                            if (key.letters.isNotEmpty()) {
                                Text(
                                    text = key.letters,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 1.sp,
                                    ),
                                    color = subFg,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioRouteSheet(
    audioState: CallAudioState,
    onSelectRoute: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val mask = audioState.supportedRouteMask
    val availableRoutes = remember(mask) {
        buildList {
            if (mask and CallAudioState.ROUTE_BLUETOOTH != 0) add(AudioRoute.BLUETOOTH)
            if (mask and CallAudioState.ROUTE_WIRED_HEADSET != 0) add(AudioRoute.WIRED_HEADSET)
            if (mask and CallAudioState.ROUTE_EARPIECE != 0) add(AudioRoute.EARPIECE)
            if (mask and CallAudioState.ROUTE_SPEAKER != 0) add(AudioRoute.SPEAKER)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "Audio output",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
            )

            availableRoutes.forEachIndexed { index, route ->
                val isSelected = audioState.route == route.route
                val icon = when (route) {
                    AudioRoute.BLUETOOTH -> Icons.Rounded.BluetoothAudio
                    AudioRoute.WIRED_HEADSET -> Icons.Rounded.Headset
                    AudioRoute.SPEAKER -> Icons.Rounded.VolumeUp
                    AudioRoute.EARPIECE, AudioRoute.WIRED_OR_EARPIECE -> Icons.Rounded.PhoneInTalk
                }
                val detail = when (route) {
                    AudioRoute.BLUETOOTH -> try {
                        audioState.activeBluetoothDevice?.name
                            ?: audioState.supportedBluetoothDevices.firstOrNull()?.name
                    } catch (_: SecurityException) {
                        null
                    }
                    AudioRoute.SPEAKER -> stringResource(R.string.audio_route_phone_speaker)
                    else -> null
                }

                Surface(
                    onClick = { onSelectRoute(route.route) },
                    shape = segmentedCardShape(index, availableRoutes.size),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(route.stringRes),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            if (!detail.isNullOrBlank()) {
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickReplySheet(
    onSelectMessage: (String) -> Unit,
    onCustomReply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val messages = remember { context.resources.getStringArray(R.array.reject_messages).toList() }
    val customLabel = stringResource(R.string.reply_custom_message)
    val totalCount = messages.size + 1

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stringResource(R.string.reject_with_message),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
            )
            messages.forEachIndexed { idx, msg ->
                Surface(
                    onClick = { onSelectMessage(msg) },
                    shape = segmentedCardShape(idx, totalCount),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
                    )
                }
            }
            Surface(
                onClick = onCustomReply,
                shape = segmentedCardShape(messages.size, totalCount),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = customLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
                )
            }
        }
    }
}

@Composable
private fun CustomReplyDialog(
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reply_with_message)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.reply_custom_hint)) },
                minLines = 2,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onSend(text) },
                enabled = text.isNotBlank(),
            ) {
                Text(stringResource(R.string.reply_send))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallNoteBottomSheet(
    callTime: Long,
    number: String,
    who: String,
    offsetSec: Long,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val at = remember(offsetSec) { CallNotesStore.formatOffset(offsetSec) }
    val earlier = remember(callTime, number) {
        CallNotesStore.forCall(context.applicationContext, callTime, number)
    }
    var noteText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(
                    text = stringResource(R.string.call_note_title, at),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.call_note_for, who),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (earlier.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        earlier.forEach { entry ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = CallNotesStore.formatOffset(entry.offsetSec.toLong()),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = entry.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                placeholder = { Text(stringResource(R.string.call_note_hint)) },
                minLines = 3,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onSave(noteText.trim()) },
                    enabled = noteText.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(stringResource(R.string.call_note_save))
                }
            }
        }
    }
}
