package com.graphium.dialer.ui.fragment

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.telephony.SubscriptionManager
import android.widget.RadioButton
import android.widget.TextView
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.slider.Slider
import com.graphium.dialer.R

class ConfigurationsFragment : Fragment() {

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) exportSettings(uri)
        }
    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importSettings(uri)
        }

    private fun exportSettings(uri: Uri) {
        val ctx = requireContext()
        try {
            val text = com.graphium.dialer.util.DialerBackup.export(ctx)
            ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
            Toast.makeText(ctx, "Settings saved", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Couldn't save the file", Toast.LENGTH_LONG).show()
        }
    }

    private fun importSettings(uri: Uri) {
        val ctx = requireContext()
        try {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
            val r = com.graphium.dialer.util.DialerBackup.import(ctx, text)
            Toast.makeText(ctx, "Loaded ${r.applied} settings, skipped ${r.skipped}", Toast.LENGTH_LONG).show()
            // draw the screens again with the loaded theme and options
            requireActivity().recreate()
        } catch (e: Exception) {
            Toast.makeText(ctx, "That isn't a dialer settings file", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val PREFS_NAME = "dialer_prefs"
        const val KEY_SORT_BY = "sort_by"
        const val KEY_NAME_DISPLAY = "name_display"
        const val KEY_BLUR_VALUE = "call_screen_blur_value"
        const val KEY_THEME = "theme_mode"
        const val KEY_CALL_STYLE = "call_screen_style"
        const val KEY_INCOMING_CONTROLS = "incoming_call_controls"

        const val INCOMING_BUTTONS = 1
        const val INCOMING_SLIDER = 2

        const val STYLE_PHOTO = 1
        const val STYLE_PLAIN = 2
        const val STYLE_DARK = 3

        const val SORT_FIRST_NAME = 1
        const val SORT_LAST_NAME = 2

        const val DISPLAY_FIRST_LAST = 1
        const val DISPLAY_LAST_FIRST = 2

        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
        const val THEME_SYSTEM = 3
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_configurations, container, false)
    }

    private var refreshRecording: () -> Unit = {}

    private val pickRecordingFolder = registerForActivityResult(
        com.chiller3.bcr.settings.OpenPersistentDocumentTree()
    ) { uri ->
        val context = context ?: return@registerForActivityResult
        if (uri != null) com.chiller3.bcr.Preferences(context).outputDir = uri
    }

    private val recordingPermissions = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val context = context ?: return@registerForActivityResult
        if (com.chiller3.bcr.Permissions.haveRequired(context)) {
            com.chiller3.bcr.Preferences(context).isCallRecordingEnabled = true
        }
        refreshRecording()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupSettings(view)
        setupRecording(view)
    }

    /** The recording settings may have been changed in BCR's screens. */
    override fun onResume() {
        super.onResume()
        refreshRecording()
    }

    /**
     * Call recording is BCR's engine: auto record, output folder (location and file names) and
     * format (encoding) here, and all of BCR's settings (rules, minimum duration, retention...).
     */
    private fun setupRecording(view: View) {
        val context = requireContext()
        val recorderPrefs = com.chiller3.bcr.Preferences(context)
        val autoRecord = view.findViewById<com.google.android.material.materialswitch.MaterialSwitch>(R.id.switch_auto_record)

        refreshRecording = {
            autoRecord.setOnCheckedChangeListener(null)
            autoRecord.isChecked = recorderPrefs.isCallRecordingEnabled &&
                com.chiller3.bcr.Permissions.haveRequired(context)
            autoRecord.setOnCheckedChangeListener(onAutoRecordChanged(recorderPrefs, autoRecord))
        }
        refreshRecording()

        fun open(section: String?) = startActivity(
            android.content.Intent(context, com.chiller3.bcr.settings.SettingsActivity::class.java).apply {
                section?.let { putExtra(com.chiller3.bcr.settings.SettingsFragment.EXTRA_OPEN, it) }
            })
        // How a recording in progress is shown, and whether "saved" pops up.
        val indicator = view.findViewById<ChipGroup>(R.id.chip_group_rec_indicator)
        when (recorderPrefs.recordingIndicator) {
            com.chiller3.bcr.Preferences.INDICATOR_NOTIFICATION ->
                view.findViewById<Chip>(R.id.chip_rec_notification).isChecked = true
            com.chiller3.bcr.Preferences.INDICATOR_BOTH ->
                view.findViewById<Chip>(R.id.chip_rec_both).isChecked = true
            else -> view.findViewById<Chip>(R.id.chip_rec_pill).isChecked = true
        }
        indicator.setOnCheckedStateChangeListener { _, ids ->
            recorderPrefs.recordingIndicator = when {
                ids.contains(R.id.chip_rec_notification) -> com.chiller3.bcr.Preferences.INDICATOR_NOTIFICATION
                ids.contains(R.id.chip_rec_both) -> com.chiller3.bcr.Preferences.INDICATOR_BOTH
                else -> com.chiller3.bcr.Preferences.INDICATOR_PILL
            }
        }
        view.findViewById<com.google.android.material.materialswitch.MaterialSwitch>(R.id.switch_saved_heads_up).apply {
            isChecked = recorderPrefs.savedNotificationHeadsUp
            setOnCheckedChangeListener { _, checked -> recorderPrefs.savedNotificationHeadsUp = checked }
        }

        // The folder picker and the file name template open directly, without BCR's sheet.
        view.findViewById<View>(R.id.btn_recording_folder).setOnClickListener {
            pickRecordingFolder.launch(null)
        }
        view.findViewById<View>(R.id.btn_recording_filenames).setOnClickListener {
            com.chiller3.bcr.dialog.FilenameTemplateDialogFragment().show(
                parentFragmentManager.beginTransaction(),
                com.chiller3.bcr.dialog.FilenameTemplateDialogFragment.TAG)
        }
        view.findViewById<View>(R.id.btn_recording_format).setOnClickListener {
            open(com.chiller3.bcr.settings.SettingsFragment.OPEN_OUTPUT_FORMAT)
        }
        view.findViewById<View>(R.id.btn_recording_settings).setOnClickListener { open(null) }
        view.findViewById<View>(R.id.btn_recordings).setOnClickListener {
            startActivity(com.graphium.dialer.ui.activity.RecordingsActivity.intent(context))
        }
    }

    private fun onAutoRecordChanged(
        recorderPrefs: com.chiller3.bcr.Preferences,
        autoRecord: com.google.android.material.materialswitch.MaterialSwitch,
    ) = android.widget.CompoundButton.OnCheckedChangeListener { _, checked ->
        val context = requireContext()
        when {
            !checked -> recorderPrefs.isCallRecordingEnabled = false
            com.chiller3.bcr.Permissions.haveRequired(context) -> recorderPrefs.isCallRecordingEnabled = true
            else -> {
                // Turning it on needs the recording permissions; it's switched on once granted.
                autoRecord.isChecked = false
                recordingPermissions.launch(com.chiller3.bcr.Permissions.REQUIRED +
                    com.chiller3.bcr.Permissions.OPTIONAL)
            }
        }
    }

    private fun setupSettings(view: View) {
        val prefs = com.graphium.dialer.util.Prefs.get(requireContext(), PREFS_NAME)

        // Theme Selection
        val themeGroup = view.findViewById<ChipGroup>(R.id.chip_group_theme)
        val currentTheme = prefs.getInt(KEY_THEME, THEME_SYSTEM)
        when (currentTheme) {
            THEME_LIGHT -> view.findViewById<Chip>(R.id.chip_theme_light).isChecked = true
            THEME_DARK -> view.findViewById<Chip>(R.id.chip_theme_dark).isChecked = true
            else -> view.findViewById<Chip>(R.id.chip_theme_system).isChecked = true
        }

        themeGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val newTheme = when {
                checkedIds.contains(R.id.chip_theme_light) -> THEME_LIGHT
                checkedIds.contains(R.id.chip_theme_dark) -> THEME_DARK
                else -> THEME_SYSTEM
            }
            prefs.edit().putInt(KEY_THEME, newTheme).apply()
            applyTheme(newTheme)
        }

        // Call screen style
        val styleGroup = view.findViewById<ChipGroup>(R.id.chip_group_call_style)
        when (prefs.getInt(KEY_CALL_STYLE, STYLE_PHOTO)) {
            STYLE_PLAIN -> view.findViewById<Chip>(R.id.chip_style_plain).isChecked = true
            STYLE_DARK -> view.findViewById<Chip>(R.id.chip_style_dark).isChecked = true
            else -> view.findViewById<Chip>(R.id.chip_style_photo).isChecked = true
        }
        styleGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val style = when {
                checkedIds.contains(R.id.chip_style_plain) -> STYLE_PLAIN
                checkedIds.contains(R.id.chip_style_dark) -> STYLE_DARK
                else -> STYLE_PHOTO
            }
            prefs.edit().putInt(KEY_CALL_STYLE, style).apply()
        }

        // Incoming call controls: fixed buttons or a slider
        val incomingGroup = view.findViewById<ChipGroup>(R.id.chip_group_incoming)
        if (prefs.getInt(KEY_INCOMING_CONTROLS, INCOMING_BUTTONS) == INCOMING_SLIDER) {
            view.findViewById<Chip>(R.id.chip_incoming_slider).isChecked = true
        } else {
            view.findViewById<Chip>(R.id.chip_incoming_buttons).isChecked = true
        }
        incomingGroup.setOnCheckedStateChangeListener { _, ids ->
            prefs.edit().putInt(KEY_INCOMING_CONTROLS,
                if (ids.contains(R.id.chip_incoming_slider)) INCOMING_SLIDER else INCOMING_BUTTONS
            ).apply()
        }

        // Sort By
        val sortGroup = view.findViewById<ChipGroup>(R.id.chip_group_sort)
        val sortBy = prefs.getInt(KEY_SORT_BY, SORT_FIRST_NAME)
        if (sortBy == SORT_FIRST_NAME) {
            view.findViewById<Chip>(R.id.chip_first_name).isChecked = true
        } else {
            view.findViewById<Chip>(R.id.chip_last_name).isChecked = true
        }

        sortGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val newSortBy =
                if (checkedIds.contains(R.id.chip_first_name)) SORT_FIRST_NAME else SORT_LAST_NAME
            prefs.edit().putInt(KEY_SORT_BY, newSortBy).apply()
        }

        // Name Display
        val displayGroup = view.findViewById<ChipGroup>(R.id.chip_group_name_display)
        val nameDisplay = prefs.getInt(KEY_NAME_DISPLAY, DISPLAY_FIRST_LAST)
        if (nameDisplay == DISPLAY_FIRST_LAST) {
            view.findViewById<Chip>(R.id.chip_first_name_first).isChecked = true
        } else {
            view.findViewById<Chip>(R.id.chip_last_name_first).isChecked = true
        }

        displayGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val newDisplay =
                if (checkedIds.contains(R.id.chip_first_name_first)) DISPLAY_FIRST_LAST else DISPLAY_LAST_FIRST
            prefs.edit().putInt(KEY_NAME_DISPLAY, newDisplay).apply()
        }

        // System Settings Buttons
        view.findViewById<View>(R.id.btn_sound_settings).setOnClickListener {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS))
        }

        view.findViewById<View>(R.id.btn_backup_export).setOnClickListener {
            exportLauncher.launch("graphium-dialer.json")
        }
        view.findViewById<View>(R.id.btn_backup_import).setOnClickListener {
            importLauncher.launch(arrayOf("application/json", "*/*"))
        }

        view.findViewById<View>(R.id.btn_sim_settings).setOnClickListener {
            showCallingAccountsDialog()
        }

        view.findViewById<View>(R.id.btn_call_settings).setOnClickListener {
            startActivity(
                android.content.Intent(
                    requireContext(),
                    com.graphium.dialer.ui.activity.settings.CallSettingsActivity::class.java
                )
            )
        }

        view.findViewById<View>(R.id.btn_block_rules).setOnClickListener {
            startActivity(
                android.content.Intent(
                    requireContext(),
                    com.graphium.dialer.ui.activity.settings.CallBlockingActivity::class.java
                )
            )
        }

        view.findViewById<View>(R.id.btn_blocked_numbers).setOnClickListener {
            startActivity(
                android.content.Intent(
                    requireContext(),
                    com.graphium.dialer.ui.activity.BlockedNumbersActivity::class.java
                )
            )
        }

        // Blur Slider
        val blurSlider = view.findViewById<Slider>(R.id.blur_slider)
        blurSlider.value = prefs.getInt(KEY_BLUR_VALUE, 30).coerceIn(0, 50).toFloat()
        blurSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                prefs.edit().putInt(KEY_BLUR_VALUE, value.toInt()).apply()
            }
        }
    }

    private fun showCallingAccountsDialog() {
        val subscriptionManager =
            requireContext().getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
        if (ActivityCompat.checkSelfPermission(
                requireContext(),
                android.Manifest.permission.READ_PHONE_STATE
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val activeSubscriptions = subscriptionManager.activeSubscriptionInfoList ?: emptyList()
        val prefs = com.graphium.dialer.util.Prefs.get(requireContext(), PREFS_NAME)
        val currentSimId = prefs.getInt("default_sim_id", -1)

        val dialogView =
            LayoutInflater.from(requireContext()).inflate(R.layout.dialog_calling_accounts, null)
        val container = dialogView.findViewById<ViewGroup>(R.id.sim_container)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle("Calling Accounts")
            .setView(dialogView)
            .setNegativeButton("Cancel", null)
            .show()

        // Add "Always Ask" option
        addSimOption(container, "Always Ask", -1, currentSimId == -1) {
            prefs.edit().putInt("default_sim_id", -1).apply()
            dialog.dismiss()
        }

        // Add each SIM card
        activeSubscriptions.forEach { info ->
            addSimOption(
                container,
                info.displayName.toString(),
                info.subscriptionId,
                currentSimId == info.subscriptionId
            ) {
                prefs.edit().putInt("default_sim_id", info.subscriptionId).apply()
                dialog.dismiss()
            }
        }
    }

    private fun addSimOption(
        container: ViewGroup,
        title: String,
        id: Int,
        isSelected: Boolean,
        onClick: () -> Unit
    ) {
        val itemView = LayoutInflater.from(container.context)
            .inflate(R.layout.item_calling_account_dialog, container, false)
        itemView.findViewById<TextView>(R.id.sim_name).text = title
        itemView.findViewById<RadioButton>(R.id.sim_selector).isChecked = isSelected
        itemView.setOnClickListener { onClick() }
        container.addView(itemView)
    }

    private fun applyTheme(themeMode: Int) {
        val mode = when (themeMode) {
            THEME_LIGHT -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            THEME_DARK -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
            else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(mode)
    }
}
