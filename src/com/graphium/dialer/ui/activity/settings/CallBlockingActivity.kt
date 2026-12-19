package com.graphium.dialer.ui.activity.settings

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.graphium.dialer.R
import com.graphium.dialer.ui.activity.BlockedNumbersActivity
import com.graphium.dialer.util.Prefs

/**
 * Rules the call screening service applies to incoming calls (besides the block list), in the
 * same card layout as the other settings screens. They live in device-protected storage, which
 * the screening service reads before the first unlock.
 */
class CallBlockingActivity : AppCompatActivity() {
    private val prefs by lazy { Prefs.get(this, Rules.PREFS) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_call_blocking)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settings_container)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = getString(R.string.call_blocking_title)

        bind(R.id.switch_block_hidden, "block_hidden", false)
        bind(R.id.switch_block_unknown, "block_unknown", false)
        bind(R.id.switch_allow_contacts, "allow_contacts", true)
        bind(R.id.switch_allow_repeat, "allow_repeat", false)
        bind(R.id.switch_silence, "block_silence", false)

        findViewById<android.view.View>(R.id.btn_patterns).setOnClickListener { editPatterns() }
        findViewById<android.view.View>(R.id.btn_blocked_list).setOnClickListener {
            startActivity(Intent(this, BlockedNumbersActivity::class.java))
        }
        showPatterns()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    private fun bind(id: Int, key: String, default: Boolean) {
        findViewById<MaterialSwitch>(id).apply {
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
        }
    }

    private fun patterns() = prefs.getString("block_patterns", "") ?: ""

    private fun showPatterns() {
        val list = patterns().split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        findViewById<TextView>(R.id.patterns_summary).text =
            if (list.isEmpty()) getString(R.string.block_patterns_none)
            else list.joinToString(", ")
    }

    private fun editPatterns() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_PHONE or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            gravity = android.view.Gravity.TOP
            setText(patterns())
            hint = "+91140\n1800*\n+44 20 ????"
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val frame = FrameLayout(this).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.block_patterns_title)
            .setMessage(R.string.block_patterns_help)
            .setView(frame)
            .setPositiveButton(R.string.call_note_save) { _, _ ->
                prefs.edit().putString("block_patterns", input.text.toString().trim()).apply()
                showPatterns()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
