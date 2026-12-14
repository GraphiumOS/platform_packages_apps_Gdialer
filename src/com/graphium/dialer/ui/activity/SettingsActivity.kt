package com.graphium.dialer.ui.activity

import com.chiller3.bcr.extension.formattedString
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.graphium.dialer.R
import android.content.Intent
import android.telecom.TelecomManager

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settings)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            insets
        }
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settings, SettingsFragment())
                .commit()
        }
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    class SettingsFragment : PreferenceFragmentCompat() {
        private var refreshRecording: () -> Unit = {}

        /** The recording settings may have been changed in BCR's screens. */
        override fun onResume() {
            super.onResume()
            refreshRecording()
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.preferences, rootKey)

            val context = requireContext()
            val recorderPrefs = com.chiller3.bcr.Preferences(context)

            // Auto record: BCR's call recording switch (the same one as in its settings and
            // the call screen). Turning it on needs the recording permissions.
            val autoRecord = findPreference<androidx.preference.SwitchPreferenceCompat>("auto_record_calls")
            val requestPermissions = registerForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
            ) {
                if (com.chiller3.bcr.Permissions.haveRequired(context)) {
                    recorderPrefs.isCallRecordingEnabled = true
                }
                autoRecord?.isChecked = recorderPrefs.isCallRecordingEnabled
            }
            autoRecord?.apply {
                isChecked = recorderPrefs.isCallRecordingEnabled &&
                    com.chiller3.bcr.Permissions.haveRequired(context)
                setOnPreferenceChangeListener { _, newValue ->
                    when {
                        newValue != true -> { recorderPrefs.isCallRecordingEnabled = false; true }
                        com.chiller3.bcr.Permissions.haveRequired(context) -> {
                            recorderPrefs.isCallRecordingEnabled = true; true
                        }
                        else -> {
                            requestPermissions.launch(com.chiller3.bcr.Permissions.REQUIRED +
                                com.chiller3.bcr.Permissions.OPTIONAL)
                            false
                        }
                    }
                }
            }

            fun openRecordingSettings(section: String?) = startActivity(
                Intent(context, com.chiller3.bcr.settings.SettingsActivity::class.java).apply {
                    section?.let { putExtra(com.chiller3.bcr.settings.SettingsFragment.EXTRA_OPEN, it) }
                })
            findPreference<Preference>("recording_folder")?.apply {
                summary = recorderPrefs.outputDirOrDefault.formattedString
                setOnPreferenceClickListener {
                    openRecordingSettings(com.chiller3.bcr.settings.SettingsFragment.OPEN_OUTPUT_DIR); true
                }
            }
            findPreference<Preference>("recording_format")?.setOnPreferenceClickListener {
                openRecordingSettings(com.chiller3.bcr.settings.SettingsFragment.OPEN_OUTPUT_FORMAT); true
            }

            refreshRecording = {
                findPreference<Preference>("recording_folder")?.summary =
                    recorderPrefs.outputDirOrDefault.formattedString
                autoRecord?.isChecked = recorderPrefs.isCallRecordingEnabled &&
                    com.chiller3.bcr.Permissions.haveRequired(context)
            }

            // Everything else of BCR's settings (rules, minimum duration, retention...).
            findPreference<Preference>("call_recording_settings")?.setOnPreferenceClickListener {
                openRecordingSettings(null)
                true
            }
            findPreference<Preference>("call_recordings")?.setOnPreferenceClickListener {
                startActivity(com.graphium.dialer.ui.activity.RecordingsActivity.intent(requireContext()))
                true
            }

            findPreference<Preference>("blocked_numbers")?.setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), BlockedNumbersActivity::class.java))
                true
            }

            findPreference<Preference>("call_waiting_settings")?.setOnPreferenceClickListener {
                val intent = Intent(requireContext(), com.graphium.dialer.ui.activity.settings.CallSettingsActivity::class.java).apply {
                    putExtra("setting_type", "call_waiting")
                }
                startActivity(intent)
                true
            }

            findPreference<Preference>("call_forwarding_settings")?.setOnPreferenceClickListener {
                val intent = Intent(requireContext(), com.graphium.dialer.ui.activity.settings.CallSettingsActivity::class.java).apply {
                    putExtra("setting_type", "call_forwarding")
                }
                startActivity(intent)
                true
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}