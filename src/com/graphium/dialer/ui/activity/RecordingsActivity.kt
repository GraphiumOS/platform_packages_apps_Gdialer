package com.graphium.dialer.ui.activity

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chiller3.bcr.Notifications
import com.graphium.dialer.R
import com.graphium.dialer.recording.RecordingStore
import com.graphium.dialer.ui.components.DialerCircleIconButton
import com.graphium.dialer.ui.components.DialerGradientBackground
import com.graphium.dialer.ui.components.DialerSearchPill
import com.graphium.dialer.ui.components.segmentedCardShape
import com.graphium.dialer.ui.theme.DialerPrefs
import com.graphium.dialer.ui.theme.GraphiumDialerTheme
import com.graphium.dialer.util.ContactHelper
import com.graphium.dialer.util.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

/**
 * Call recordings: all of them (from the settings), or those of one number (from the call log).
 * Plays, searches, sorts, renames, shares and deletes recordings.
 */
class RecordingsActivity : AppCompatActivity() {

    private var activeIntent by mutableStateOf<Intent?>(null)
    private var intentTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        activeIntent = intent

        setContent {
            val themeMode = remember { DialerPrefs.getTheme(this) }
            val dynamicColor = remember { DialerPrefs.isDynamicColor(this) }

            GraphiumDialerTheme(
                themePref = themeMode,
                dynamicColor = dynamicColor,
            ) {
                RecordingsScreen(
                    requestIntent = activeIntent,
                    intentTick = intentTick,
                    onBack = { finish() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        activeIntent = intent
        intentTick++
    }

    companion object {
        const val EXTRA_NUMBER = "number"
        const val EXTRA_CALL_TIME = "call_time"

        private const val UI_PREFS = "recordings_ui"
        private const val KEY_SORT = "sort"
        private const val SORT_NEWEST = 0
        private const val SORT_OLDEST = 1
        private const val SORT_NAME = 2
        private const val SORT_LONGEST = 3
        private const val SORT_SHORTEST = 4

        /** All recordings, or those of [number]; plays the one of the call at [callTime]. */
        fun intent(context: Context, number: String? = null, callTime: Long = -1L) =
            Intent(context, RecordingsActivity::class.java).apply {
                number?.let { putExtra(EXTRA_NUMBER, it) }
                if (callTime > 0) putExtra(EXTRA_CALL_TIME, callTime)
            }
    }
}

private data class RecordingItem(
    val recording: RecordingStore.Recording,
    val name: String,
    val durationMs: Long,
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun RecordingsScreen(
    requestIntent: Intent?,
    intentTick: Int,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val numberFilter = remember(requestIntent, intentTick) {
        requestIntent?.getStringExtra(RecordingsActivity.EXTRA_NUMBER)
    }

    var sortMode by remember {
        mutableIntStateOf(Prefs.get(context, "recordings_ui").getInt("sort", 0))
    }
    var query by remember { mutableStateOf("") }
    var loadedItems by remember { mutableStateOf<List<RecordingItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedUris by remember { mutableStateOf<Set<Uri>>(emptySet()) }
    var playingItem by remember { mutableStateOf<RecordingItem?>(null) }
    var playDirectly by remember { mutableStateOf(false) }

    var showSortSheet by remember { mutableStateOf(false) }
    var deleteSingleTarget by remember { mutableStateOf<RecordingItem?>(null) }
    var showDeleteSelectedConfirm by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<RecordingItem?>(null) }

    val isSelecting = selectedUris.isNotEmpty()
    BackHandler(enabled = isSelecting) {
        selectedUris = emptySet()
    }

    suspend fun loadRecordings(intentToProcess: Intent? = null) {
        isLoading = true
        val fetched = withContext(Dispatchers.IO) {
            val all = RecordingStore.list(context)
            val list = numberFilter?.let { RecordingStore.forNumber(context, it) } ?: all
            val names = mutableMapOf<String, String>()
            list.map { r ->
                val resolvedName = names.getOrPut(r.number) {
                    ContactHelper.getContactName(context, r.number) ?: r.number
                }
                RecordingItem(r, resolvedName, RecordingStore.durationMs(context, r))
            }
        }
        loadedItems = fetched
        selectedUris = selectedUris.intersect(fetched.map { it.recording.uri }.toSet())
        isLoading = false

        val playUriStr = intentToProcess?.getStringExtra(Notifications.EXTRA_PLAY_URI)
        if (playUriStr != null) {
            intentToProcess.removeExtra(Notifications.EXTRA_PLAY_URI)
            playDirectly = true
            val uri = Uri.parse(playUriStr)
            val found = fetched.firstOrNull { it.recording.uri == uri }
                ?: withContext(Dispatchers.IO) { unindexedRecordingItem(context, uri) }
            if (found != null) {
                playingItem = found
            } else {
                onBack()
            }
        }
    }

    LaunchedEffect(requestIntent, intentTick) {
        playDirectly = false
        loadRecordings(requestIntent)
    }

    val visibleItems = remember(loadedItems, sortMode, query) {
        val sorted = when (sortMode) {
            1 -> loadedItems.sortedBy { it.recording.callTime }
            2 -> loadedItems.sortedWith(compareBy({ it.name.lowercase() }, { -it.recording.callTime }))
            3 -> loadedItems.sortedByDescending { it.durationMs }
            4 -> loadedItems.sortedBy { it.durationMs }
            else -> loadedItems.sortedByDescending { it.recording.callTime }
        }
        val q = query.trim()
        if (q.isEmpty()) {
            sorted
        } else {
            val digits = q.filter { it.isDigit() }
            sorted.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.recording.number.contains(q, ignoreCase = true) ||
                    (digits.length >= 2 && it.recording.number.filter { c -> c.isDigit() }.contains(digits))
            }
        }
    }

    fun toggleSelect(item: RecordingItem) {
        val uri = item.recording.uri
        selectedUris = if (uri in selectedUris) selectedUris - uri else selectedUris + uri
    }

    fun shareSingle(item: RecordingItem) {
        val uri = RecordingStore.shareUri(context, item.recording)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = RecordingStore.mimeType(context, item.recording)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, context.getString(R.string.action_share_recording)))
    }

    fun shareSelected() {
        val chosen = visibleItems.filter { it.recording.uri in selectedUris }
        if (chosen.isEmpty()) return
        val uris = ArrayList(chosen.map { RecordingStore.shareUri(context, it.recording) })
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "audio/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(null, uris.first()).also { clip ->
                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            }
        }
        context.startActivity(Intent.createChooser(send, context.getString(R.string.action_share_recording)))
    }

    DialerGradientBackground(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                // Header / Selection Bar
                if (isSelecting) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(26.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { selectedUris = emptySet() }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear selection",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            Text(
                                text = stringResource(R.string.recordings_selected_count, selectedUris.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    val all = visibleItems.map { it.recording.uri }.toSet()
                                    selectedUris = if (selectedUris.containsAll(all)) emptySet() else all
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SelectAll,
                                    contentDescription = "Select all",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DialerCircleIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            onClick = onBack,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.title_recordings),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (!numberFilter.isNullOrBlank()) {
                                Text(
                                    text = numberFilter,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        DialerCircleIconButton(
                            icon = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort recordings",
                            onClick = { showSortSheet = true },
                        )
                    }

                    // Search bar
                    DialerSearchPill(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.recordings_search_hint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (!isLoading && visibleItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(32.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.size(64.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.recordings_empty),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = if (isSelecting) 96.dp else 28.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        items(
                            count = visibleItems.size,
                            key = { visibleItems[it].recording.uri.toString() },
                        ) { index ->
                            val item = visibleItems[index]
                            val isSelected = item.recording.uri in selectedUris
                            val subtitleText = remember(item) { formatRecordingSubtitle(context, item) }
                            val shape = segmentedCardShape(index, visibleItems.size)

                            Surface(
                                shape = shape,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = if (isSelected) BorderStroke(
                                    1.5.dp,
                                    MaterialTheme.colorScheme.primary,
                                ) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .combinedClickable(
                                        onClick = {
                                            if (isSelecting) {
                                                toggleSelect(item)
                                            } else {
                                                playDirectly = false
                                                playingItem = item
                                            }
                                        },
                                        onLongClick = { toggleSelect(item) },
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.size(44.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = when {
                                                    isSelected -> Icons.Rounded.Check
                                                    item.recording.incoming -> Icons.AutoMirrored.Rounded.CallReceived
                                                    else -> Icons.AutoMirrored.Rounded.CallMade
                                                },
                                                contentDescription = null,
                                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = subtitleText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    if (!isSelecting) {
                                        IconButton(onClick = { shareSingle(item) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = stringResource(R.string.action_share_recording),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = { deleteSingleTarget = item }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.action_delete_recording),
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Multi-Select Action Dock
            AnimatedVisibility(
                visible = isSelecting,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { shareSelected() }) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                        if (selectedUris.size == 1) {
                            TextButton(
                                onClick = {
                                    renameTarget = visibleItems.firstOrNull { it.recording.uri in selectedUris }
                                },
                            ) {
                                Icon(
                                    Icons.Rounded.DriveFileRenameOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_rename))
                            }
                        }
                        TextButton(
                            onClick = { showDeleteSelectedConfirm = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_delete))
                        }
                    }
                }
            }
        }
    }

    // Audio Player Bottom Sheet
    playingItem?.let { current ->
        RecordingPlayerSheet(
            item = current,
            onShare = { shareSingle(current) },
            onDismiss = {
                playingItem = null
                if (playDirectly) onBack()
            },
        )
    }

    // Sort Bottom Sheet
    if (showSortSheet) {
        val sortOptions = listOf(
            0 to stringResource(R.string.recordings_sort_newest),
            1 to stringResource(R.string.recordings_sort_oldest),
            2 to stringResource(R.string.recordings_sort_name),
            3 to stringResource(R.string.recordings_sort_longest),
            4 to stringResource(R.string.recordings_sort_shortest),
        )
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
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
                    text = "Sort recordings",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
                )
                sortOptions.forEachIndexed { idx, (mode, label) ->
                    val active = sortMode == mode
                    Surface(
                        onClick = {
                            sortMode = mode
                            Prefs.get(context, "recordings_ui").edit().putInt("sort", mode).apply()
                            showSortSheet = false
                        },
                        shape = segmentedCardShape(idx, sortOptions.size),
                        color = if (active) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (active) {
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

    // Delete single recording dialog
    deleteSingleTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteSingleTarget = null },
            title = { Text(stringResource(R.string.action_delete_recording)) },
            text = { Text(stringResource(R.string.confirm_delete_recording)) },
            confirmButton = {
                Button(
                    onClick = {
                        deleteSingleTarget = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                RecordingStore.delete(context, target.recording)
                            }
                            loadRecordings()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteSingleTarget = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    // Delete multiple recordings dialog
    if (showDeleteSelectedConfirm) {
        val doomed = visibleItems.filter { it.recording.uri in selectedUris }
        val message = context.resources.getQuantityString(
            R.plurals.recordings_delete_selected_message,
            doomed.size,
            doomed.size,
        )
        AlertDialog(
            onDismissRequest = { showDeleteSelectedConfirm = false },
            title = { Text(stringResource(R.string.recordings_delete_selected_title)) },
            text = { Text(message) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteSelectedConfirm = false
                        selectedUris = emptySet()
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                doomed.forEach { RecordingStore.delete(context, it.recording) }
                            }
                            loadRecordings()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedConfirm = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    // Rename recording dialog
    renameTarget?.let { target ->
        val initialBase = remember(target) { target.name.substringBeforeLast('.', target.name) }
        var newName by remember(target) { mutableStateOf(initialBase) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.action_rename_recording)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val candidate = newName.trim()
                        renameTarget = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                RecordingStore.rename(context, target.recording, candidate)
                            }
                            if (!ok) {
                                Toast.makeText(context, R.string.rename_recording_failed, Toast.LENGTH_SHORT).show()
                            }
                            selectedUris = emptySet()
                            loadRecordings()
                        }
                    },
                    enabled = newName.isNotBlank(),
                ) {
                    Text(stringResource(R.string.action_rename))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordingPlayerSheet(
    item: RecordingItem,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val subtitleText = remember(item) { formatRecordingSubtitle(context, item) }

    var isPrepared by remember(item) { mutableStateOf(false) }
    var isPlaying by remember(item) { mutableStateOf(false) }
    var durationMs by remember(item) { mutableFloatStateOf(item.durationMs.coerceAtLeast(1L).toFloat()) }
    var positionMs by remember(item) { mutableFloatStateOf(0f) }
    var isDragging by remember(item) { mutableStateOf(false) }

    val mediaPlayer = remember(item) { MediaPlayer() }

    DisposableEffect(item) {
        var failed = false
        try {
            mediaPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            mediaPlayer.setDataSource(context, item.recording.uri)
            mediaPlayer.setOnPreparedListener { mp ->
                isPrepared = true
                durationMs = mp.duration.coerceAtLeast(1).toFloat()
                mp.start()
                isPlaying = true
            }
            mediaPlayer.setOnCompletionListener { mp ->
                mp.seekTo(0)
                positionMs = 0f
                isPlaying = false
            }
            mediaPlayer.prepareAsync()
        } catch (_: Exception) {
            failed = true
            Toast.makeText(context, R.string.recording_cant_play, Toast.LENGTH_LONG).show()
            onDismiss()
        }

        onDispose {
            runCatching {
                if (!failed && mediaPlayer.isPlaying) mediaPlayer.stop()
                mediaPlayer.release()
            }
        }
    }

    LaunchedEffect(item, isPrepared, isPlaying, isDragging) {
        while (isPrepared && isPlaying) {
            if (!isDragging) {
                positionMs = runCatching { mediaPlayer.currentPosition.toFloat() }
                    .getOrDefault(positionMs)
                    .coerceIn(0f, durationMs)
            }
            delay(200L)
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
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.action_share_recording),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Slider(
                value = positionMs.coerceIn(0f, durationMs),
                onValueChange = {
                    isDragging = true
                    positionMs = it
                },
                onValueChangeFinished = {
                    isDragging = false
                    if (isPrepared) {
                        runCatching { mediaPlayer.seekTo(positionMs.toInt()) }
                    }
                },
                valueRange = 0f..durationMs.coerceAtLeast(1f),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = DateUtils.formatElapsedTime((positionMs / 1000f).toLong()),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = DateUtils.formatElapsedTime((durationMs / 1000f).toLong()),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                onClick = {
                    if (!isPrepared) return@Surface
                    if (mediaPlayer.isPlaying) {
                        mediaPlayer.pause()
                        isPlaying = false
                    } else {
                        mediaPlayer.start()
                        isPlaying = true
                    }
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.action_pause else R.string.action_play,
                        ),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        }
    }
}

private fun unindexedRecordingItem(context: Context, uri: Uri): RecordingItem? {
    val recording = RecordingStore.forUri(context, uri)
        ?: RecordingStore.Recording(uri, System.currentTimeMillis(), true, "", emptyList())
    val name = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (_: Exception) {
        null
    } ?: uri.lastPathSegment ?: context.getString(R.string.title_recordings)
    return RecordingItem(recording, name, RecordingStore.durationMs(context, recording))
}

private fun formatRecordingSubtitle(context: Context, item: RecordingItem): String {
    val date = Date(item.recording.callTime)
    val time = DateFormat.getMediumDateFormat(context).format(date) + " " +
        DateFormat.getTimeFormat(context).format(date)
    return context.getString(
        R.string.recording_subtitle,
        time,
        DateUtils.formatElapsedTime(item.durationMs / 1000L),
    )
}
