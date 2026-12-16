package com.graphium.dialer.ui.activity

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.graphium.dialer.R
import com.graphium.dialer.model.ContactDetail
import com.graphium.dialer.model.DetailType
import com.graphium.dialer.model.FullContact
import com.graphium.dialer.notes.CallNotesStore
import com.graphium.dialer.recording.RecordingStore
import com.graphium.dialer.ui.adapter.CallLogEntry
import com.graphium.dialer.ui.adapter.CallLogItem
import com.graphium.dialer.ui.components.DialerAvatar
import com.graphium.dialer.ui.components.DialerCircleIconButton
import com.graphium.dialer.ui.components.DialerGradientBackground
import com.graphium.dialer.ui.components.DialerSectionHeader
import com.graphium.dialer.ui.components.segmentedCardShape
import com.graphium.dialer.ui.theme.DialerPrefs
import com.graphium.dialer.ui.theme.GraphiumDialerTheme
import com.graphium.dialer.util.CallLogHelper
import com.graphium.dialer.util.ContactHelper
import com.graphium.dialer.util.ContactSharing
import com.graphium.dialer.util.makeCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

class ContactDetailsActivity : AppCompatActivity() {

    private var reloadTick by mutableIntStateOf(0)
    private var pendingDeleteContactId: String? = null

    private val writeContactsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val id = pendingDeleteContactId
        pendingDeleteContactId = null
        if (granted && id != null) {
            deleteContactSafely(id)
        } else if (!granted) {
            Toast.makeText(this, "Contacts permission required to delete", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteContactSafely(contactId: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDeleteContactId = contactId
            writeContactsLauncher.launch(Manifest.permission.WRITE_CONTACTS)
            return
        }
        try {
            val contactUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId)
            contentResolver.delete(contactUri, null, null)
            Toast.makeText(this, "Contact deleted", Toast.LENGTH_SHORT).show()
            finish()
        } catch (_: SecurityException) {
            Toast.makeText(this, "Contacts permission required to delete", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Could not delete contact", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialName = intent.getStringExtra(EXTRA_NAME)
        val number = intent.getStringExtra(EXTRA_NUMBER) ?: ""
        val showHistory = intent.getBooleanExtra(EXTRA_SHOW_HISTORY, false)

        setContent {
            val themeMode = remember(reloadTick) { DialerPrefs.getTheme(this) }
            val dynamicColor = remember(reloadTick) { DialerPrefs.isDynamicColor(this) }

            GraphiumDialerTheme(
                themePref = themeMode,
                dynamicColor = dynamicColor,
            ) {
                ContactDetailsScreen(
                    initialName = initialName,
                    number = number,
                    showHistory = showHistory,
                    reloadTick = reloadTick,
                    onBack = { finish() },
                    onCall = { target -> makeCall(target) },
                    onMessage = { target ->
                        runCatching {
                            startActivity(
                                Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("smsto:$target")
                                },
                            )
                        }
                    },
                    onShare = { full, displayName ->
                        shareContact(full, displayName, number)
                    },
                    onEditOrAdd = { contactId, displayName ->
                        val editIntent = if (contactId != null) {
                            Intent(Intent.ACTION_EDIT).apply {
                                data = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId)
                            }
                        } else {
                            Intent(Intent.ACTION_INSERT).apply {
                                type = ContactsContract.Contacts.CONTENT_TYPE
                                putExtra(ContactsContract.Intents.Insert.PHONE, number)
                                if (!displayName.isNullOrBlank() && displayName != number) {
                                    putExtra(ContactsContract.Intents.Insert.NAME, displayName)
                                }
                            }
                        }
                        runCatching { startActivity(editIntent) }
                    },
                    onDeleteContact = { contactId ->
                        deleteContactSafely(contactId)
                    },
                    onOpenRecordings = {
                        startActivity(RecordingsActivity.intent(this, number))
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reloadTick++
    }

    private fun shareContact(full: FullContact?, displayName: String?, number: String) {
        val phones = ArrayList<ContactSharing.Entry>()
        val emails = ArrayList<ContactSharing.Entry>()
        val addresses = ArrayList<ContactSharing.Entry>()
        val all = full?.details ?: emptyList()
        for (d in all) {
            val entry = ContactSharing.Entry(d.label, d.value)
            when (d.type) {
                DetailType.PHONE -> phones.add(entry)
                DetailType.EMAIL -> emails.add(entry)
                DetailType.ADDRESS -> addresses.add(entry)
            }
        }
        if (phones.isEmpty() && number.isNotBlank()) {
            phones.add(ContactSharing.Entry("Mobile", number))
        }
        val contactId = full?.id
        val vcardUri = if (contactId != null) ContactSharing.vcardUri(this, contactId) else null
        ContactSharing.show(this, full?.name ?: displayName, phones, emails, addresses, vcardUri)
    }

    companion object {
        private const val EXTRA_NAME = "extra_name"
        private const val EXTRA_NUMBER = "extra_number"
        private const val EXTRA_SHOW_HISTORY = "extra_show_history"

        fun getStartIntent(context: Context, name: String?, number: String, showHistory: Boolean = false): Intent {
            return Intent(context, ContactDetailsActivity::class.java).apply {
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_NUMBER, number)
                putExtra(EXTRA_SHOW_HISTORY, showHistory)
            }
        }
    }
}

private data class ContactDetailsUiState(
    val displayName: String,
    val contactId: String? = null,
    val fullContact: FullContact? = null,
    val isBlocked: Boolean = false,
    val recordingsCount: Int = 0,
    val historyGroups: List<Pair<String, List<CallLogEntry>>> = emptyList(),
)

@Composable
private fun ContactDetailsScreen(
    initialName: String?,
    number: String,
    showHistory: Boolean,
    reloadTick: Int,
    onBack: () -> Unit,
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit,
    onShare: (FullContact?, String?) -> Unit,
    onEditOrAdd: (String?, String?) -> Unit,
    onDeleteContact: (String) -> Unit,
    onOpenRecordings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var uiState by remember {
        mutableStateOf(
            ContactDetailsUiState(
                displayName = initialName?.takeIf { it.isNotBlank() } ?: number,
            ),
        )
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    suspend fun loadData() {
        val loaded = withContext(Dispatchers.IO) {
            val latestName = ContactHelper.getContactName(context, number)
            val finalName = latestName?.takeIf { it.isNotBlank() }
                ?: initialName?.takeIf { it.isNotBlank() }
                ?: number
            val contactId = ContactHelper.tryFindContactIdByNumber(context, number)
            val full = if (contactId != null) {
                ContactHelper.getFullContactDetails(context, contactId)
            } else null
            val blocked = ContactHelper.isNumberBlocked(context, number)
            val recordingsCount = RecordingStore.forNumber(context, number).size
            val historyGroups = if (showHistory) {
                val logs = CallLogHelper.fetchCallLogs(context, number)
                groupCallLogItems(CallLogHelper.groupCallLogs(logs, aggregate = false))
            } else emptyList()

            ContactDetailsUiState(
                displayName = full?.name?.takeIf { it.isNotBlank() } ?: finalName,
                contactId = contactId,
                fullContact = full,
                isBlocked = blocked,
                recordingsCount = recordingsCount,
                historyGroups = historyGroups,
            )
        }
        uiState = loaded
    }

    LaunchedEffect(number, showHistory, reloadTick) {
        loadData()
    }

    val phones = remember(uiState.fullContact, number) {
        val found = uiState.fullContact?.details?.filter { it.type == DetailType.PHONE }.orEmpty()
        if (found.isNotEmpty()) found
        else if (number.isNotBlank()) listOf(
            ContactDetail(value = number, label = "Mobile", icon = 0, type = DetailType.PHONE),
        )
        else emptyList()
    }
    val emails = remember(uiState.fullContact) {
        uiState.fullContact?.details?.filter { it.type == DetailType.EMAIL }.orEmpty()
    }
    val addresses = remember(uiState.fullContact) {
        uiState.fullContact?.details?.filter { it.type == DetailType.ADDRESS }.orEmpty()
    }

    DialerGradientBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DialerCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialerCircleIconButton(
                        icon = if (uiState.contactId != null) Icons.Rounded.Edit else Icons.Rounded.PersonAdd,
                        contentDescription = stringResource(
                            if (uiState.contactId != null) R.string.edit else R.string.add,
                        ),
                        onClick = { onEditOrAdd(uiState.contactId, uiState.displayName) },
                    )
                    if (uiState.contactId != null) {
                        DialerCircleIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            onClick = { showDeleteConfirm = true },
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            ) {
                // Hero Avatar & Name
                item(key = "hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        DialerAvatar(
                            label = uiState.displayName.ifBlank { "#" },
                            photoUri = uiState.fullContact?.photoUri,
                            size = 112.dp,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = uiState.displayName.ifBlank { number },
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        if (number.isNotBlank() && uiState.displayName != number) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = number,
                                style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Quick Actions Row
                item(key = "quick_actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QuickActionButton(
                            icon = Icons.Rounded.Call,
                            label = "Call",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            onClick = { onCall(number) },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionButton(
                            icon = Icons.Rounded.Message,
                            label = "Message",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = { onMessage(number) },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionButton(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = { onShare(uiState.fullContact, uiState.displayName) },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionButton(
                            icon = if (uiState.isBlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                            label = stringResource(if (uiState.isBlocked) R.string.unblock else R.string.block),
                            containerColor = if (uiState.isBlocked) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (uiState.isBlocked) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSurface,
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        if (uiState.isBlocked) {
                                            ContactHelper.unblockNumber(context, number)
                                        } else {
                                            ContactHelper.blockNumber(context, number)
                                        }
                                    }
                                    loadData()
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Recordings shortcut card if any recordings exist for this number
                if (uiState.recordingsCount > 0) {
                    item(key = "recordings_shortcut") {
                        Surface(
                            onClick = onOpenRecordings,
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 18.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.title_recordings),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                    Text(
                                        text = "${uiState.recordingsCount} saved ${if (uiState.recordingsCount == 1) "recording" else "recordings"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }
                }

                // Phone section
                if (phones.isNotEmpty()) {
                    item(key = "phones_header") {
                        DialerSectionHeader(title = "Phone")
                    }
                    items(count = phones.size, key = { "phone_$it" }) { idx ->
                        val detail = phones[idx]
                        ContactDetailRow(
                            icon = Icons.Rounded.Call,
                            value = detail.value,
                            label = detail.label,
                            index = idx,
                            total = phones.size,
                            onClick = { onCall(detail.value) },
                            trailing = {
                                IconButton(onClick = { onMessage(detail.value) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Message,
                                        contentDescription = "Message",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { copyToClipboard(context, detail.value) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                    }
                }

                // Email section
                if (emails.isNotEmpty()) {
                    item(key = "emails_header") {
                        Spacer(modifier = Modifier.height(10.dp))
                        DialerSectionHeader(title = "Email")
                    }
                    items(count = emails.size, key = { "email_$it" }) { idx ->
                        val detail = emails[idx]
                        ContactDetailRow(
                            icon = Icons.Rounded.Email,
                            value = detail.value,
                            label = detail.label,
                            index = idx,
                            total = emails.size,
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${detail.value}")),
                                    )
                                }
                            },
                            trailing = {
                                IconButton(onClick = { copyToClipboard(context, detail.value) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                    }
                }

                // Address section
                if (addresses.isNotEmpty()) {
                    item(key = "addresses_header") {
                        Spacer(modifier = Modifier.height(10.dp))
                        DialerSectionHeader(title = "Address")
                    }
                    items(count = addresses.size, key = { "address_$it" }) { idx ->
                        val detail = addresses[idx]
                        ContactDetailRow(
                            icon = Icons.Rounded.LocationOn,
                            value = detail.value,
                            label = detail.label,
                            index = idx,
                            total = addresses.size,
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("geo:0,0?q=${Uri.encode(detail.value)}"),
                                        ),
                                    )
                                }
                            },
                            trailing = {
                                IconButton(onClick = { copyToClipboard(context, detail.value) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                    }
                }

                // Call History section
                if (showHistory && uiState.historyGroups.isNotEmpty()) {
                    item(key = "history_section_spacer") {
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                    uiState.historyGroups.forEach { (header, entries) ->
                        item(key = "hist_hdr_$header") {
                            DialerSectionHeader(title = header)
                        }
                        items(count = entries.size, key = { "hist_${header}_${entries[it].id}" }) { idx ->
                            val entry = entries[idx]
                            ContactHistoryRow(
                                entry = entry,
                                index = idx,
                                total = entries.size,
                                onClick = { onCall(entry.number) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && uiState.contactId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete contact?") },
            text = { Text("Delete ${uiState.displayName} from your contacts?") },
            confirmButton = {
                Button(
                    onClick = {
                        val id = uiState.contactId
                        showDeleteConfirm = false
                        if (id != null) onDeleteContact(id)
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
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        modifier = modifier.height(74.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ContactDetailRow(
    icon: ImageVector,
    value: String,
    label: String,
    index: Int,
    total: Int,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Surface(
        onClick = onClick,
        shape = segmentedCardShape(index, total),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.5.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (label.isNotBlank()) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                trailing()
            }
        }
    }
}

@Composable
private fun ContactHistoryRow(
    entry: CallLogEntry,
    index: Int,
    total: Int,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val (typeIcon, typeLabel, typeTint) = when (entry.type) {
        CallLog.Calls.INCOMING_TYPE -> Triple(
            Icons.AutoMirrored.Rounded.CallReceived,
            "Incoming",
            MaterialTheme.colorScheme.primary,
        )
        CallLog.Calls.OUTGOING_TYPE -> Triple(
            Icons.AutoMirrored.Rounded.CallMade,
            "Outgoing",
            MaterialTheme.colorScheme.secondary,
        )
        CallLog.Calls.MISSED_TYPE -> Triple(
            Icons.AutoMirrored.Rounded.CallMissed,
            "Missed",
            MaterialTheme.colorScheme.error,
        )
        CallLog.Calls.BLOCKED_TYPE -> Triple(
            Icons.Rounded.Block,
            "Blocked",
            MaterialTheme.colorScheme.error,
        )
        else -> Triple(
            Icons.AutoMirrored.Rounded.CallMissed,
            "Declined",
            MaterialTheme.colorScheme.error,
        )
    }

    val dateTime = remember(entry.date) {
        val d = Date(entry.date)
        DateFormat.getMediumDateFormat(context).format(d) + " · " +
            DateFormat.getTimeFormat(context).format(d)
    }
    val durationText = remember(entry.duration) {
        if (entry.duration > 0) DateUtils.formatElapsedTime(entry.duration) else null
    }
    val notes = remember(entry.date, entry.number) {
        CallNotesStore.forCall(context.applicationContext, entry.date, entry.number)
    }

    Surface(
        onClick = onClick,
        shape = segmentedCardShape(index, total),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.5.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = typeIcon,
                    contentDescription = typeLabel,
                    tint = typeTint,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(typeLabel)
                            if (entry.count > 1) append(" (${entry.count})")
                            if (durationText != null) append(" · $durationText")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (entry.type == CallLog.Calls.MISSED_TYPE) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = dateTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (notes.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        notes.forEach { n ->
                            Text(
                                text = "${CallNotesStore.formatOffset(n.offsetSec.toLong())}  ${n.text}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun groupCallLogItems(items: List<CallLogItem>): List<Pair<String, List<CallLogEntry>>> {
    val result = mutableListOf<Pair<String, MutableList<CallLogEntry>>>()
    var currentTitle = "Call history"
    var currentList = mutableListOf<CallLogEntry>()
    items.forEach { item ->
        when (item) {
            is CallLogItem.Header -> {
                if (currentList.isNotEmpty()) {
                    result.add(currentTitle to currentList)
                    currentList = mutableListOf()
                }
                currentTitle = item.title
            }
            is CallLogItem.Entry -> currentList.add(item.entry)
        }
    }
    if (currentList.isNotEmpty()) {
        result.add(currentTitle to currentList)
    }
    return result
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Contact info", text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}
