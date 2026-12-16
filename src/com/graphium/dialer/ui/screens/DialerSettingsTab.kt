package com.graphium.dialer.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.chiller3.bcr.Preferences as BcrPreferences
import com.chiller3.bcr.settings.SettingsActivity as BcrSettingsActivity
import com.chiller3.bcr.settings.SettingsFragment as BcrSettingsFragment
import com.graphium.dialer.ui.activity.BlockedNumbersActivity
import com.graphium.dialer.ui.activity.RecordingsActivity
import com.graphium.dialer.ui.activity.settings.CallBlockingActivity
import com.graphium.dialer.ui.activity.settings.CallSettingsActivity
import com.graphium.dialer.ui.components.DialerSectionHeader
import com.graphium.dialer.ui.components.DialerSwitch
import com.graphium.dialer.ui.components.segmentedCardShape
import com.graphium.dialer.ui.theme.DialerPrefs
import kotlin.math.roundToInt

@Composable
fun DialerSettingsTab(
    themePref: Int,
    dynamicColor: Boolean,
    sortBy: Int,
    nameDisplay: Int,
    callStyle: Int,
    incomingControls: Int,
    blurValue: Int,
    autoRecordEnabled: Boolean,
    recIndicator: Int,
    savedHeadsUp: Boolean,
    onThemeChanged: (Int) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onSortByChanged: (Int) -> Unit,
    onNameDisplayChanged: (Int) -> Unit,
    onCallStyleChanged: (Int) -> Unit,
    onIncomingControlsChanged: (Int) -> Unit,
    onBlurChanged: (Int) -> Unit,
    onAutoRecordToggle: (Boolean) -> Unit,
    onRecIndicatorChanged: (Int) -> Unit,
    onSavedHeadsUpChanged: (Boolean) -> Unit,
    onPickRecordingFolder: () -> Unit,
    onOpenFilenameTemplate: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
    val context = LocalContext.current
    var showSimDialog by remember { mutableStateOf(false) }
    var currentDefaultSim by remember { mutableIntStateOf(DialerPrefs.getDefaultSimId(context)) }

    fun openBcr(section: String?) {
        context.startActivity(
            Intent(context, BcrSettingsActivity::class.java).apply {
                section?.let { putExtra(BcrSettingsFragment.EXTRA_OPEN, it) }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // Call Recording (BCR)
        item { DialerSectionHeader("Call recording") }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.GraphicEq,
                title = "Recordings",
                subtitle = "Play, share, rename or delete recorded calls",
                shape = segmentedCardShape(0, 7),
                onClick = { context.startActivity(RecordingsActivity.intent(context)) },
            )
        }
        item {
            SettingsToggleRow(
                icon = Icons.Rounded.RadioButtonChecked,
                title = "Auto record calls",
                subtitle = "Record calls automatically per recording rules",
                checked = autoRecordEnabled,
                shape = segmentedCardShape(1, 7),
                onCheckedChange = onAutoRecordToggle,
            )
        }
        item {
            Surface(
                shape = segmentedCardShape(2, 7),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text("Recording indicator", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            BcrPreferences.INDICATOR_PILL to "Call screen pill",
                            BcrPreferences.INDICATOR_NOTIFICATION to "Notification",
                            BcrPreferences.INDICATOR_BOTH to "Both",
                        ).forEach { (id, label) ->
                            SettingsOptionPill(
                                label = label,
                                selected = recIndicator == id,
                                onClick = { onRecIndicatorChanged(id) },
                            )
                        }
                    }
                }
            }
        }
        item {
            SettingsToggleRow(
                icon = Icons.Rounded.NotificationsActive,
                title = "Saved recording heads-up",
                subtitle = "Show pop-up notification when recording finishes",
                checked = savedHeadsUp,
                shape = segmentedCardShape(3, 7),
                onCheckedChange = onSavedHeadsUpChanged,
            )
        }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.Folder,
                title = "Recording folder",
                subtitle = "Choose storage location for call recordings",
                shape = segmentedCardShape(4, 7),
                onClick = onPickRecordingFolder,
            )
        }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.Description,
                title = "File name template",
                subtitle = "Customize how recording files are named",
                shape = segmentedCardShape(5, 7),
                onClick = onOpenFilenameTemplate,
            )
        }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.AudioFile,
                title = "Format & advanced recording rules",
                subtitle = "Codec, sample rate, retention & per-contact rules",
                shape = segmentedCardShape(6, 7),
                onClick = { openBcr(null) },
            )
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }

        // Call Screen Appearance
        item { DialerSectionHeader("Call screen") }
        item {
            Surface(
                shape = segmentedCardShape(0, 3),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Call screen style", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            DialerPrefs.STYLE_PHOTO to "Photo background",
                            DialerPrefs.STYLE_PLAIN to "Plain",
                            DialerPrefs.STYLE_DARK to "Dark",
                        ).forEach { (id, label) ->
                            SettingsOptionPill(label = label, selected = callStyle == id, onClick = { onCallStyleChanged(id) })
                        }
                    }
                }
            }
        }
        item {
            Surface(
                shape = segmentedCardShape(1, 3),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text("Incoming call controls", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsOptionPill(
                            label = "Answer / Decline buttons",
                            selected = incomingControls == DialerPrefs.INCOMING_BUTTONS,
                            onClick = { onIncomingControlsChanged(DialerPrefs.INCOMING_BUTTONS) },
                        )
                        SettingsOptionPill(
                            label = "Slide pill",
                            selected = incomingControls == DialerPrefs.INCOMING_SLIDER,
                            onClick = { onIncomingControlsChanged(DialerPrefs.INCOMING_SLIDER) },
                        )
                    }
                }
            }
        }
        item {
            Surface(
                shape = segmentedCardShape(2, 3),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BlurOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Background photo blur", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        Text(if (blurValue == 0) "Off" else "$blurValue", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = blurValue.toFloat(),
                        onValueChange = { onBlurChanged(it.roundToInt()) },
                        valueRange = 0f..50f,
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }

        // Calling & Blocking
        item { DialerSectionHeader("Calls & blocking") }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.SimCard,
                title = "Calling accounts & default SIM",
                subtitle = if (currentDefaultSim == -1) "Always ask" else "SIM #$currentDefaultSim",
                shape = segmentedCardShape(0, 5),
                onClick = { showSimDialog = true },
            )
        }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.Call,
                title = "Call settings",
                subtitle = "Call forwarding, call waiting & voicemail",
                shape = segmentedCardShape(1, 5),
                onClick = { context.startActivity(Intent(context, CallSettingsActivity::class.java)) },
            )
        }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.Security,
                title = "Call blocking rules",
                subtitle = "Screen unknown, hidden or spam callers",
                shape = segmentedCardShape(2, 5),
                onClick = { context.startActivity(Intent(context, CallBlockingActivity::class.java)) },
            )
        }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.Block,
                title = "Blocked numbers",
                subtitle = "Manage your blocked numbers list",
                shape = segmentedCardShape(3, 5),
                onClick = { context.startActivity(Intent(context, BlockedNumbersActivity::class.java)) },
            )
        }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.VolumeUp,
                title = "Sound & vibration",
                subtitle = "Ringtone, dialpad tones and haptics",
                shape = segmentedCardShape(4, 5),
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                },
            )
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }

        // Appearance & Display
        item { DialerSectionHeader("Appearance & display") }
        item {
            val count = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 4 else 3
            Surface(
                shape = segmentedCardShape(0, count),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Contrast, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Theme", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            DialerPrefs.THEME_SYSTEM to "System",
                            DialerPrefs.THEME_LIGHT to "Light",
                            DialerPrefs.THEME_DARK to "Dark",
                            DialerPrefs.THEME_AMOLED to "AMOLED",
                        ).forEach { (id, label) ->
                            SettingsOptionPill(label = label, selected = themePref == id, onClick = { onThemeChanged(id) })
                        }
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            item {
                SettingsToggleRow(
                    icon = Icons.Rounded.Palette,
                    title = "Dynamic wallpaper color",
                    subtitle = "Tint dialer surfaces with Monet colors",
                    checked = dynamicColor,
                    shape = segmentedCardShape(1, 4),
                    onCheckedChange = onDynamicColorChanged,
                )
            }
        }
        item {
            val count = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 4 else 3
            val idx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 2 else 1
            Surface(
                shape = segmentedCardShape(idx, count),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SortByAlpha, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Sort contacts by", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsOptionPill("First name", sortBy == DialerPrefs.SORT_FIRST_NAME) {
                            onSortByChanged(DialerPrefs.SORT_FIRST_NAME)
                        }
                        SettingsOptionPill("Last name", sortBy == DialerPrefs.SORT_LAST_NAME) {
                            onSortByChanged(DialerPrefs.SORT_LAST_NAME)
                        }
                    }
                }
            }
        }
        item {
            val count = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 4 else 3
            val idx = count - 1
            Surface(
                shape = segmentedCardShape(idx, count),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                    Text("Name format", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsOptionPill("First name first", nameDisplay == DialerPrefs.DISPLAY_FIRST_LAST) {
                            onNameDisplayChanged(DialerPrefs.DISPLAY_FIRST_LAST)
                        }
                        SettingsOptionPill("Last name first", nameDisplay == DialerPrefs.DISPLAY_LAST_FIRST) {
                            onNameDisplayChanged(DialerPrefs.DISPLAY_LAST_FIRST)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(14.dp)) }

        // Backup & restore
        item { DialerSectionHeader("Backup & restore") }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.FileUpload,
                title = "Export dialer settings",
                subtitle = "Save preferences & rules to a JSON file",
                shape = segmentedCardShape(0, 2),
                onClick = onExportBackup,
            )
        }
        item {
            SettingsActionRow(
                icon = Icons.Rounded.FileDownload,
                title = "Import dialer settings",
                subtitle = "Restore preferences from a backup file",
                shape = segmentedCardShape(1, 2),
                onClick = onImportBackup,
            )
        }
    }

    if (showSimDialog) {
        val sims = remember {
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
                sm.activeSubscriptionInfoList.orEmpty().map { it.subscriptionId to it.displayName.toString() }
            } else {
                emptyList()
            }
        }
        val options = listOf(-1 to "Always ask") + sims
        AlertDialog(
            onDismissRequest = { showSimDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Calling accounts") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { (id, label) ->
                        val selected = id == currentDefaultSim
                        Surface(
                            onClick = {
                                currentDefaultSim = id
                                DialerPrefs.setDefaultSimId(context, id)
                                showSimDialog = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSimDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    shape: Shape,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    shape: Shape,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(8.dp))
            DialerSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun SettingsOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(14.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
