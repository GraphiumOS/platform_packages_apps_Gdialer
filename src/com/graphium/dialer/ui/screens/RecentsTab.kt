package com.graphium.dialer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.graphium.dialer.notes.CallNotesStore
import com.graphium.dialer.recording.RecordingStore
import com.graphium.dialer.ui.activity.ContactDetailsActivity
import com.graphium.dialer.ui.activity.DialerActivity
import com.graphium.dialer.ui.activity.RecordingsActivity
import com.graphium.dialer.ui.adapter.CallLogEntry
import com.graphium.dialer.ui.adapter.CallLogItem
import com.graphium.dialer.ui.components.DialerAvatar
import com.graphium.dialer.ui.components.DialerSectionHeader
import com.graphium.dialer.ui.components.segmentedCardShape
import com.graphium.dialer.util.CallLogHelper
import com.graphium.dialer.util.makeCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val RECENTS_FILTER_ALL = -1
private const val RECENTS_FILTER_UNKNOWN = -2

private sealed class RecentsRow {
    data class SectionHeader(val title: String) : RecentsRow()
    data class EntryRow(val entry: CallLogEntry, val indexInGroup: Int, val groupSize: Int) : RecentsRow()
}

@Composable
fun RecentsTab(
    logs: List<CallLogEntry>,
    isLoading: Boolean,
    searchQuery: String,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var filterType by remember { mutableIntStateOf(RECENTS_FILTER_ALL) }
    var sheetEntry by remember { mutableStateOf<CallLogEntry?>(null) }

    val filters = remember {
        listOf(
            RECENTS_FILTER_ALL to "All",
            CallLog.Calls.MISSED_TYPE to "Missed",
            CallLog.Calls.INCOMING_TYPE to "Incoming",
            CallLog.Calls.OUTGOING_TYPE to "Outgoing",
            RECENTS_FILTER_UNKNOWN to "Unknown",
        )
    }

    val rows = remember(logs, filterType, searchQuery) {
        val q = searchQuery.trim()
        val byType = when (filterType) {
            CallLog.Calls.MISSED_TYPE -> logs.filter { it.type == CallLog.Calls.MISSED_TYPE }
            CallLog.Calls.INCOMING_TYPE -> logs.filter { it.type == CallLog.Calls.INCOMING_TYPE }
            CallLog.Calls.OUTGOING_TYPE -> logs.filter { it.type == CallLog.Calls.OUTGOING_TYPE }
            RECENTS_FILTER_UNKNOWN -> logs.filter { it.number.isBlank() || it.name.isNullOrBlank() }
            else -> logs
        }
        val byQuery = if (q.isEmpty()) byType else {
            byType.filter {
                it.number.contains(q, ignoreCase = true) ||
                    (it.name?.contains(q, ignoreCase = true) == true)
            }
        }
        val grouped = CallLogHelper.groupCallLogs(byQuery)
        buildRecentsRows(grouped)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Filter pill strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            filters.forEach { (id, label) ->
                val selected = filterType == id
                Surface(
                    onClick = { filterType = id },
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        if (isLoading && logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else if (rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching calls" else "No recent calls",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap the dialpad button to make a phone call.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 176.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(
                    items = rows,
                    key = { idx, row ->
                        when (row) {
                            is RecentsRow.SectionHeader -> "hdr_${row.title}_$idx"
                            is RecentsRow.EntryRow -> "log_${row.entry.id}_${row.entry.count}"
                        }
                    },
                ) { idx, row ->
                    when (row) {
                        is RecentsRow.SectionHeader -> {
                            if (idx > 0) Spacer(modifier = Modifier.height(10.dp))
                            DialerSectionHeader(title = row.title)
                        }

                        is RecentsRow.EntryRow -> {
                            CallLogRowCard(
                                entry = row.entry,
                                shape = segmentedCardShape(row.indexInGroup, row.groupSize),
                                onClick = { sheetEntry = row.entry },
                                onLongClick = { sheetEntry = row.entry },
                                onCallClick = { context.makeCall(row.entry.number) },
                            )
                        }
                    }
                }
            }
        }
    }

    sheetEntry?.let { entry ->
        CallEntryOptionsSheet(
            entry = entry,
            onDismiss = { sheetEntry = null },
            onCall = {
                sheetEntry = null
                context.makeCall(entry.number)
            },
            onMessage = {
                sheetEntry = null
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${entry.number}")))
                }
            },
            onEditBeforeCall = {
                sheetEntry = null
                context.startActivity(
                    Intent(context, DialerActivity::class.java).putExtra("edit_number", entry.number),
                )
            },
            onCopy = {
                sheetEntry = null
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Phone number", entry.number))
                Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
            },
            onOpenDetails = {
                sheetEntry = null
                context.startActivity(
                    ContactDetailsActivity.getStartIntent(context, entry.name, entry.number, showHistory = true),
                )
            },
            onAddToContacts = {
                sheetEntry = null
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_INSERT).apply {
                            type = ContactsContract.Contacts.CONTENT_TYPE
                            putExtra(ContactsContract.Intents.Insert.PHONE, entry.number)
                        },
                    )
                }
            },
            onOpenRecordings = {
                sheetEntry = null
                context.startActivity(RecordingsActivity.intent(context, entry.number, entry.date))
            },
            onToggleBlock = {
                sheetEntry = null
                scope.launch {
                    withContext(Dispatchers.IO) {
                        if (entry.isBlocked) CallLogHelper.unblockNumber(context, entry.number)
                        else CallLogHelper.blockNumber(context, entry.number)
                    }
                    Toast.makeText(
                        context,
                        if (entry.isBlocked) "Number unblocked" else "Number blocked",
                        Toast.LENGTH_SHORT,
                    ).show()
                    onRefresh()
                }
            },
            onDeleteEntry = {
                sheetEntry = null
                scope.launch {
                    withContext(Dispatchers.IO) { CallLogHelper.deleteCallLog(context, entry.id) }
                    onRefresh()
                }
            },
            onClearHistory = {
                sheetEntry = null
                scope.launch {
                    withContext(Dispatchers.IO) { CallLogHelper.clearHistoryForNumber(context, entry.number) }
                    onRefresh()
                }
            },
        )
    }
}

private fun buildRecentsRows(items: List<CallLogItem>): List<RecentsRow> {
    val out = mutableListOf<RecentsRow>()
    var i = 0
    while (i < items.size) {
        when (val item = items[i]) {
            is CallLogItem.Header -> {
                out += RecentsRow.SectionHeader(item.title)
                i++
            }
            is CallLogItem.Entry -> {
                val batch = mutableListOf<CallLogEntry>()
                while (i < items.size && items[i] is CallLogItem.Entry) {
                    batch += (items[i] as CallLogItem.Entry).entry
                    i++
                }
                batch.forEachIndexed { idx, e ->
                    out += RecentsRow.EntryRow(e, idx, batch.size)
                }
            }
        }
    }
    return out
}

@Composable
private fun CallLogRowCard(
    entry: CallLogEntry,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCallClick: () -> Unit,
) {
    val displayName = entry.name?.takeIf { it.isNotBlank() } ?: entry.number.ifBlank { "Unknown" }
    val isMissed = entry.type == CallLog.Calls.MISSED_TYPE || entry.type == CallLog.Calls.REJECTED_TYPE
    val directionIcon = when (entry.type) {
        CallLog.Calls.INCOMING_TYPE -> Icons.Rounded.CallReceived
        CallLog.Calls.OUTGOING_TYPE -> Icons.Rounded.CallMade
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> Icons.Rounded.CallMissed
        else -> Icons.Rounded.Call
    }
    val directionTint = when (entry.type) {
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> MaterialTheme.colorScheme.error
        CallLog.Calls.OUTGOING_TYPE -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.tertiary
    }
    val whenLabel = remember(entry.date) { formatCallTimestamp(entry.date) }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DialerAvatar(
                label = displayName,
                photoUri = entry.photoUri,
                size = 44.dp,
                fontSize = 17.sp,
            )
            Spacer(modifier = Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (isMissed) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                        color = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (entry.count > 1) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isMissed) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        ) {
                            Text(
                                text = "${entry.count}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMissed) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (entry.isBlocked) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.errorContainer,
                        ) {
                            Text(
                                text = "Blocked",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = directionIcon,
                        contentDescription = null,
                        tint = directionTint,
                        modifier = Modifier.size(14.dp),
                    )
                    val meta = buildString {
                        append(whenLabel)
                        if (entry.duration > 0L) {
                            append(" · ")
                            append(DateUtils.formatElapsedTime(entry.duration))
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (entry.number.isNotBlank()) {
                IconButton(onClick = onCallClick) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Call $displayName",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CallEntryOptionsSheet(
    entry: CallLogEntry,
    onDismiss: () -> Unit,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onEditBeforeCall: () -> Unit,
    onCopy: () -> Unit,
    onOpenDetails: () -> Unit,
    onAddToContacts: () -> Unit,
    onOpenRecordings: () -> Unit,
    onToggleBlock: () -> Unit,
    onDeleteEntry: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var hasRecordings by remember(entry.number) { mutableStateOf(false) }
    var callNotes by remember(entry.id) { mutableStateOf<List<CallNotesStore.Note>>(emptyList()) }

    LaunchedEffect(entry.id, entry.number) {
        withContext(Dispatchers.IO) {
            hasRecordings = RecordingStore.forNumber(context, entry.number).isNotEmpty()
            callNotes = CallNotesStore.forCall(context, entry.date, entry.number)
        }
    }

    val displayName = entry.name?.takeIf { it.isNotBlank() } ?: entry.number.ifBlank { "Unknown" }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DialerAvatar(label = displayName, photoUri = entry.photoUri, size = 48.dp, fontSize = 18.sp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (entry.number.isNotBlank() && entry.number != displayName) {
                        Text(
                            text = entry.number,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Quick action pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SheetQuickPill(Icons.Rounded.Call, "Call", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, onCall, Modifier.weight(1f))
                SheetQuickPill(Icons.Rounded.Message, "Message", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, onMessage, Modifier.weight(1f))
                SheetQuickPill(Icons.Rounded.Info, "Details", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface, onOpenDetails, Modifier.weight(1f))
            }

            if (callNotes.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Notes, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(16.dp))
                            Text("Call notes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                        callNotes.forEach { n ->
                            Text(
                                text = "${CallNotesStore.formatOffset(n.offsetSec.toLong())} · ${n.text}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }

            val itemsList = buildList<Triple<ImageVector, String, () -> Unit>> {
                if (hasRecordings) add(Triple(Icons.Rounded.GraphicEq, "Call recordings", onOpenRecordings))
                if (entry.name.isNullOrBlank() && entry.number.isNotBlank()) {
                    add(Triple(Icons.Rounded.PersonAdd, "Add to contacts", onAddToContacts))
                }
                add(Triple(Icons.Rounded.Dialpad, "Edit number before calling", onEditBeforeCall))
                add(Triple(Icons.Rounded.ContentCopy, "Copy number", onCopy))
                add(Triple(Icons.Rounded.Block, if (entry.isBlocked) "Unblock number" else "Block number", onToggleBlock))
                add(Triple(Icons.Rounded.DeleteOutline, "Delete this call log", onDeleteEntry))
                add(Triple(Icons.Rounded.DeleteSweep, "Clear history for this number", onClearHistory))
            }

            itemsList.forEachIndexed { idx, (icon, label, action) ->
                val destructive = label.startsWith("Delete") || label.startsWith("Clear") || label == "Block number"
                Surface(
                    onClick = action,
                    shape = segmentedCardShape(idx, itemsList.size, outer = 20.dp, inner = 6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SheetQuickPill(
    icon: ImageVector,
    label: String,
    bg: Color,
    fg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = bg,
        contentColor = fg,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun formatCallTimestamp(millis: Long): String {
    val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
    return if (DateUtils.isToday(millis)) {
        timeStr
    } else if (DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS)) {
        "Yesterday · $timeStr"
    } else {
        "${SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(millis))} · $timeStr"
    }
}
