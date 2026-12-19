package com.graphium.dialer.ui.activity

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.chiller3.bcr.Permissions as BcrPermissions
import com.chiller3.bcr.Preferences as BcrPreferences
import com.chiller3.bcr.dialog.FilenameTemplateDialogFragment
import com.chiller3.bcr.settings.OpenPersistentDocumentTree
import com.graphium.dialer.ui.adapter.CallLogEntry
import com.graphium.dialer.ui.components.DialerCircleIconButton
import com.graphium.dialer.ui.components.DialerGradientBackground
import com.graphium.dialer.ui.components.DialerSearchPill
import com.graphium.dialer.ui.components.DialerTabDestination
import com.graphium.dialer.ui.components.FloatingDialerNavBar
import com.graphium.dialer.ui.screens.DialerContactItem
import com.graphium.dialer.ui.screens.DialerContactsTab
import com.graphium.dialer.ui.screens.DialerSettingsTab
import com.graphium.dialer.ui.screens.RecentsTab
import com.graphium.dialer.ui.theme.DialerPrefs
import com.graphium.dialer.ui.theme.GraphiumDialerTheme
import com.graphium.dialer.util.CallLogHelper
import com.graphium.dialer.util.DialerBackup
import com.graphium.dialer.util.makeCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private var logsState by mutableStateOf<List<CallLogEntry>>(emptyList())
    private var logsLoading by mutableStateOf(true)
    private var contactsState by mutableStateOf<List<DialerContactItem>>(emptyList())
    private var contactsLoading by mutableStateOf(true)
    private var searchQuery by mutableStateOf("")

    private var themePrefState by mutableIntStateOf(DialerPrefs.THEME_SYSTEM)
    private var dynamicColorState by mutableStateOf(false)
    private var sortByState by mutableIntStateOf(DialerPrefs.SORT_FIRST_NAME)
    private var nameDisplayState by mutableIntStateOf(DialerPrefs.DISPLAY_FIRST_LAST)
    private var callStyleState by mutableIntStateOf(DialerPrefs.STYLE_PHOTO)
    private var incomingControlsState by mutableIntStateOf(DialerPrefs.INCOMING_BUTTONS)
    private var blurValueState by mutableIntStateOf(30)

    private var autoRecordState by mutableStateOf(false)
    private var recIndicatorState by mutableIntStateOf(BcrPreferences.INDICATOR_PILL)
    private var savedHeadsUpState by mutableStateOf(false)

    private val permsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        refreshAllData()
    }

    private val pickRecordingFolder = registerForActivityResult(OpenPersistentDocumentTree()) { uri ->
        if (uri != null) {
            BcrPreferences(this).outputDir = uri
            Toast.makeText(this, "Recording folder updated", Toast.LENGTH_SHORT).show()
        }
    }

    private val recordingPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (BcrPermissions.haveRequired(this)) {
            BcrPreferences(this).isCallRecordingEnabled = true
        }
        syncBcrPrefs()
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) exportSettings(uri)
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) importSettings(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        syncPrefs()
        syncBcrPrefs()
        handleIncomingIntent(intent)

        val needed = arrayOf(
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_PHONE_STATE,
        ).filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isNotEmpty()) {
            permsLauncher.launch(needed.toTypedArray())
        } else {
            refreshAllData()
        }

        setContent {
            GraphiumDialerTheme(
                themePref = themePrefState,
                dynamicColor = dynamicColorState,
            ) {
                val pagerState = rememberPagerState(
                    initialPage = 0,
                    pageCount = { DialerTabDestination.entries.size },
                )
                val scope = rememberCoroutineScope()
                val currentTab = DialerTabDestination.entries.getOrElse(pagerState.currentPage) {
                    DialerTabDestination.RECENTS
                }

                DialerGradientBackground {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Top Graphium header
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                        ) {
                                            Text(
                                                text = "Graphium",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = currentTab.label,
                                            style = MaterialTheme.typography.headlineLarge,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                    }

                                    DialerCircleIconButton(
                                        icon = Icons.Rounded.GraphicEq,
                                        contentDescription = "Call recordings",
                                        onClick = { startActivity(RecordingsActivity.intent(this@MainActivity)) },
                                    )
                                }

                                if (currentTab != DialerTabDestination.SETTINGS) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    DialerSearchPill(
                                        query = searchQuery,
                                        onQueryChange = { searchQuery = it },
                                        placeholder = if (currentTab == DialerTabDestination.RECENTS) {
                                            "Search recent calls…"
                                        } else {
                                            "Search ${contactsState.size} contacts…"
                                        },
                                    )
                                }
                            }

                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 1,
                                modifier = Modifier.weight(1f),
                            ) { page ->
                                when (page) {
                                    0 -> RecentsTab(
                                        logs = logsState,
                                        isLoading = logsLoading,
                                        searchQuery = searchQuery,
                                        onRefresh = { loadCallLogs() },
                                    )

                                    1 -> DialerContactsTab(
                                        contacts = contactsState,
                                        isLoading = contactsLoading,
                                        searchQuery = searchQuery,
                                        sortBy = sortByState,
                                        nameDisplay = nameDisplayState,
                                        onContactClick = { c ->
                                            startActivity(
                                                ContactDetailsActivity.getStartIntent(
                                                    this@MainActivity,
                                                    c.name,
                                                    c.number,
                                                    showHistory = true,
                                                ),
                                            )
                                        },
                                        onCallClick = { c -> makeCall(c.number) },
                                    )

                                    else -> DialerSettingsTab(
                                        themePref = themePrefState,
                                        dynamicColor = dynamicColorState,
                                        sortBy = sortByState,
                                        nameDisplay = nameDisplayState,
                                        callStyle = callStyleState,
                                        incomingControls = incomingControlsState,
                                        blurValue = blurValueState,
                                        autoRecordEnabled = autoRecordState,
                                        recIndicator = recIndicatorState,
                                        savedHeadsUp = savedHeadsUpState,
                                        onThemeChanged = { mode ->
                                            themePrefState = mode
                                            DialerPrefs.setTheme(this@MainActivity, mode)
                                            applyNightMode(mode)
                                        },
                                        onDynamicColorChanged = { enabled ->
                                            dynamicColorState = enabled
                                            DialerPrefs.setDynamicColor(this@MainActivity, enabled)
                                        },
                                        onSortByChanged = { sort ->
                                            sortByState = sort
                                            DialerPrefs.setSortBy(this@MainActivity, sort)
                                        },
                                        onNameDisplayChanged = { display ->
                                            nameDisplayState = display
                                            DialerPrefs.setNameDisplay(this@MainActivity, display)
                                        },
                                        onCallStyleChanged = { style ->
                                            callStyleState = style
                                            DialerPrefs.setCallStyle(this@MainActivity, style)
                                        },
                                        onIncomingControlsChanged = { controls ->
                                            incomingControlsState = controls
                                            DialerPrefs.setIncomingControls(this@MainActivity, controls)
                                        },
                                        onBlurChanged = { blur ->
                                            blurValueState = blur
                                            DialerPrefs.setBlurValue(this@MainActivity, blur)
                                        },
                                        onAutoRecordToggle = { enabled ->
                                            val bcr = BcrPreferences(this@MainActivity)
                                            if (!enabled) {
                                                bcr.isCallRecordingEnabled = false
                                                syncBcrPrefs()
                                            } else if (BcrPermissions.haveRequired(this@MainActivity)) {
                                                bcr.isCallRecordingEnabled = true
                                                syncBcrPrefs()
                                            } else {
                                                recordingPermissionsLauncher.launch(
                                                    BcrPermissions.REQUIRED + BcrPermissions.OPTIONAL,
                                                )
                                            }
                                        },
                                        onRecIndicatorChanged = { ind ->
                                            recIndicatorState = ind
                                            BcrPreferences(this@MainActivity).recordingIndicator = ind
                                        },
                                        onSavedHeadsUpChanged = { enabled ->
                                            savedHeadsUpState = enabled
                                            BcrPreferences(this@MainActivity).savedNotificationHeadsUp = enabled
                                        },
                                        onPickRecordingFolder = { pickRecordingFolder.launch(null) },
                                        onOpenFilenameTemplate = {
                                            FilenameTemplateDialogFragment().show(
                                                supportFragmentManager,
                                                FilenameTemplateDialogFragment.TAG,
                                            )
                                        },
                                        onExportBackup = { exportBackupLauncher.launch("graphium-dialer.json") },
                                        onImportBackup = {
                                            importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                                        },
                                    )
                                }
                            }
                        }

                        // Floating Dialpad FAB on Recents & Contacts
                        AnimatedVisibility(
                            visible = currentTab != DialerTabDestination.SETTINGS,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 20.dp, bottom = 104.dp),
                        ) {
                            FloatingActionButton(
                                onClick = { startActivity(Intent(this@MainActivity, DialerActivity::class.java)) },
                                shape = RoundedCornerShape(22.dp),
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Dialpad,
                                    contentDescription = "Open dialpad",
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        FloatingDialerNavBar(
                            current = currentTab,
                            onSelect = { dest ->
                                scope.launch { pagerState.animateScrollToPage(dest.index) }
                            },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        syncPrefs()
        syncBcrPrefs()
        refreshAllData()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_DIAL || intent?.action == Intent.ACTION_VIEW) {
            val dialIntent = Intent(this, DialerActivity::class.java).apply {
                action = intent.action
                data = intent.data
                intent.extras?.let { putExtras(it) }
            }
            startActivity(dialIntent)
        }
    }

    private fun syncPrefs() {
        themePrefState = DialerPrefs.getTheme(this)
        dynamicColorState = DialerPrefs.isDynamicColor(this)
        sortByState = DialerPrefs.getSortBy(this)
        nameDisplayState = DialerPrefs.getNameDisplay(this)
        callStyleState = DialerPrefs.getCallStyle(this)
        incomingControlsState = DialerPrefs.getIncomingControls(this)
        blurValueState = DialerPrefs.getBlurValue(this)
    }

    private fun syncBcrPrefs() {
        val bcr = BcrPreferences(this)
        autoRecordState = bcr.isCallRecordingEnabled && BcrPermissions.haveRequired(this)
        recIndicatorState = bcr.recordingIndicator
        savedHeadsUpState = bcr.savedNotificationHeadsUp
    }

    private fun applyNightMode(themeMode: Int) {
        val mode = when (themeMode) {
            DialerPrefs.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            DialerPrefs.THEME_DARK, DialerPrefs.THEME_AMOLED -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        if (AppCompatDelegate.getDefaultNightMode() != mode) {
            AppCompatDelegate.setDefaultNightMode(mode)
        }
    }

    private fun refreshAllData() {
        loadCallLogs()
        loadContacts()
    }

    private fun loadCallLogs() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG)
            != PackageManager.PERMISSION_GRANTED
        ) {
            logsLoading = false
            return
        }
        lifecycleScope.launch {
            logsState = withContext(Dispatchers.IO) { CallLogHelper.fetchCallLogs(this@MainActivity) }
            logsLoading = false
        }
    }

    private fun loadContacts() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            contactsLoading = false
            return
        }
        lifecycleScope.launch {
            contactsState = withContext(Dispatchers.IO) { queryContacts() }
            contactsLoading = false
        }
    }

    private fun queryContacts(): List<DialerContactItem> {
        val starredIds = mutableSetOf<String>()
        runCatching {
            contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID),
                "${ContactsContract.Contacts.STARRED} = 1",
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) c.getString(0)?.let { starredIds.add(it) }
            }
        }

        val out = mutableListOf<DialerContactItem>()
        val seen = mutableSetOf<String>()
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ),
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: ""
                val name = c.getString(1) ?: "Unknown"
                val num = c.getString(2) ?: ""
                val photo = c.getString(3)
                val key = "$name|${num.replace(Regex("[^0-9+]"), "")}"
                if (seen.add(key)) {
                    out.add(DialerContactItem(id, name, num, photo, id in starredIds))
                }
            }
        }
        return out
    }

    private fun exportSettings(uri: Uri) {
        try {
            val text = DialerBackup.export(this)
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
            Toast.makeText(this, "Settings saved", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Couldn't save the file", Toast.LENGTH_LONG).show()
        }
    }

    private fun importSettings(uri: Uri) {
        try {
            val text = contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
            val r = DialerBackup.import(this, text)
            Toast.makeText(this, "Loaded ${r.applied} settings, skipped ${r.skipped}", Toast.LENGTH_LONG).show()
            syncPrefs()
            syncBcrPrefs()
            applyNightMode(themePrefState)
        } catch (_: Exception) {
            Toast.makeText(this, "That isn't a dialer settings file", Toast.LENGTH_LONG).show()
        }
    }
}
