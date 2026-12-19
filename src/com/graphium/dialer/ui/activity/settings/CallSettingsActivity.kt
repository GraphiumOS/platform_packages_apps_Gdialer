package com.graphium.dialer.ui.activity.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.graphium.dialer.R
import com.graphium.dialer.telephony.SupplementaryServices
import com.graphium.dialer.telephony.SupplementaryServices.Condition
import com.graphium.dialer.util.makeCall

/**
 * Call forwarding (always, busy, unanswered, unreachable) and call waiting, per SIM. The codes
 * run in the app, so the network's answer is shown and the rows follow the last known state.
 */
class CallSettingsActivity : AppCompatActivity() {

    private var subId = SupplementaryServices.defaultSubId()
    private lateinit var cwSwitch: MaterialSwitch
    private lateinit var cwStatus: TextView
    private val rows = mutableMapOf<Condition, Row>()
    private var binding = false

    private class Row(val view: View, val status: TextView, val toggle: MaterialSwitch)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_call_settings)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settings_container)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = getString(R.string.cf_title)

        cwSwitch = findViewById(R.id.cw_switch)
        cwStatus = findViewById(R.id.cw_status)
        cwSwitch.setOnCheckedChangeListener { _, checked ->
            if (!binding) setWaiting(checked)
        }

        val container = findViewById<LinearLayout>(R.id.cf_container)
        val titles = mapOf(
            Condition.ALWAYS to R.string.cf_always, Condition.BUSY to R.string.cf_busy,
            Condition.NO_ANSWER to R.string.cf_no_answer,
            Condition.UNREACHABLE to R.string.cf_unreachable)
        Condition.values().forEachIndexed { i, c ->
            val item = LayoutInflater.from(this).inflate(R.layout.item_forwarding_rule, container, false)
            item.findViewById<TextView>(R.id.rule_title).setText(titles.getValue(c))
            val row = Row(item, item.findViewById(R.id.rule_status), item.findViewById(R.id.rule_switch))
            rows[c] = row
            // Tapping the row edits the number; the switch turns it on (with the saved number) or off.
            item.setOnClickListener { askNumber(c) }
            row.toggle.setOnCheckedChangeListener { _, checked ->
                if (binding) return@setOnCheckedChangeListener
                if (!checked) {
                    runCode(SupplementaryServices.disableCode(c)) { ok ->
                        if (ok) SupplementaryServices.save(this, subId, c, false, null)
                        refresh()
                    }
                } else {
                    val number = SupplementaryServices.savedNumber(this, subId, c)
                    if (number.isEmpty()) askNumber(c) else enable(c, number, null)
                }
            }
            container.addView(item)
            if (i < Condition.values().size - 1) {
                container.addView(com.google.android.material.divider.MaterialDivider(this))
            }
        }

        findViewById<MaterialButton>(R.id.btn_cf_check).setOnClickListener { checkStatus() }
        findViewById<MaterialButton>(R.id.btn_cf_disable_all).setOnClickListener {
            runCode(SupplementaryServices.DISABLE_ALL) { ok ->
                if (ok) SupplementaryServices.saveAllOff(this, subId)
                refresh()
            }
        }

        setupSim()
        refresh()
        queryWaitingStatus()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    // ---- SIM ----

    private fun hasPhoneState() = ActivityCompat.checkSelfPermission(this,
        Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    private fun setupSim() {
        if (!hasPhoneState()) return
        val subs = getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList
            ?: return
        if (subs.size < 2) return
        val btn = findViewById<MaterialButton>(R.id.btn_sim)
        fun label() {
            val name = subs.firstOrNull { it.subscriptionId == subId }?.displayName
                ?: subs.first().displayName
            btn.text = getString(R.string.cf_sim, name)
        }
        if (subs.none { it.subscriptionId == subId }) subId = subs.first().subscriptionId
        label()
        btn.visibility = View.VISIBLE
        btn.setOnClickListener {
            MaterialAlertDialogBuilder(this).setTitle(R.string.cf_choose_sim)
                .setItems(subs.map { it.displayName.toString() }.toTypedArray()) { _, which ->
                    subId = subs[which].subscriptionId
                    label(); refresh(); queryWaitingStatus()
                }.show()
        }
    }

    // ---- forwarding ----

    private fun refresh() {
        binding = true
        Condition.values().forEach { c ->
            val row = rows.getValue(c)
            val on = SupplementaryServices.savedEnabled(this, subId, c)
            val number = SupplementaryServices.savedNumber(this, subId, c)
            row.toggle.isChecked = on
            row.status.text = if (on && number.isNotEmpty()) getString(R.string.cf_on_to, number)
                else if (number.isNotEmpty()) "${getString(R.string.cf_off)} · $number"
                else getString(R.string.cf_off)
        }
        binding = false
    }

    private fun askNumber(c: Condition) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_PHONE
            hint = getString(R.string.cf_number_hint)
            setText(SupplementaryServices.savedNumber(this@CallSettingsActivity, subId, c))
        }
        val delay = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = getString(R.string.cf_delay_hint)
            setText("20")
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
            if (c == Condition.NO_ANSWER) addView(delay)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.cf_forward_to)
            .setView(box)
            .setPositiveButton(R.string.cf_turn_on) { _, _ ->
                val number = input.text.toString().replace(" ", "")
                if (number.isNotEmpty()) {
                    // The network accepts 5..30 s in steps of 5.
                    val secs = ((delay.text.toString().toIntOrNull() ?: 20).coerceIn(5, 30) / 5) * 5
                    enable(c, number, if (c == Condition.NO_ANSWER) secs else null)
                }
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> refresh() }
            .setOnCancelListener { refresh() }
            .show()
    }

    private fun enable(c: Condition, number: String, secs: Int?) {
        runCode(SupplementaryServices.enableCode(c, number, secs)) { ok ->
            if (ok) SupplementaryServices.save(this, subId, c, true, number)
            refresh()
        }
    }

    /** Asks the network for the state of each forwarding and shows its answers. */
    private fun checkStatus() {
        val answers = StringBuilder()
        val all = Condition.values()
        fun next(i: Int) {
            if (i == all.size) {
                MaterialAlertDialogBuilder(this).setTitle(R.string.cf_result_title)
                    .setMessage(answers.toString().trim())
                    .setPositiveButton(android.R.string.ok, null).show()
                return
            }
            SupplementaryServices.run(this, subId, SupplementaryServices.queryCode(all[i])) { r ->
                answers.append(getString(when (all[i]) {
                    Condition.ALWAYS -> R.string.cf_always; Condition.BUSY -> R.string.cf_busy
                    Condition.NO_ANSWER -> R.string.cf_no_answer; else -> R.string.cf_unreachable
                })).append(": ").append(r.message).append("\n\n")
                next(i + 1)
            }
        }
        next(0)
    }

    // ---- waiting ----

    private fun setWaiting(on: Boolean) {
        runCode(if (on) SupplementaryServices.WAITING_ON else SupplementaryServices.WAITING_OFF) { ok ->
            getSharedPreferences("cw", MODE_PRIVATE).edit()
                .putBoolean("$subId", if (ok) on else !on).apply()
            showWaiting(if (ok) on else !on, checked = ok)
        }
    }

    private fun showWaiting(on: Boolean, checked: Boolean) {
        binding = true
        cwSwitch.isChecked = on
        cwStatus.text = getString(if (on) R.string.cw_on else R.string.cw_off) +
            if (checked) "" else " · " + getString(R.string.cw_unknown)
        binding = false
    }

    /** The modem's own answer where the platform can give it (Android 11 and later). */
    private fun queryWaitingStatus() {
        val saved = getSharedPreferences("cw", MODE_PRIVATE).getBoolean("$subId", true)
        showWaiting(saved, checked = false)
        if (!hasPhoneState()) return
        try {
            val tm = getSystemService(TelephonyManager::class.java).createForSubscriptionId(subId)
            tm.getCallWaitingStatus(mainExecutor) { status ->
                when (status) {
                    TelephonyManager.CALL_WAITING_STATUS_ENABLED -> showWaiting(true, true)
                    TelephonyManager.CALL_WAITING_STATUS_DISABLED -> showWaiting(false, true)
                    else -> {}
                }
            }
        } catch (e: Exception) {
            // keep the last known state
        }
    }

    // ---- running codes ----

    /** Runs [code], with a progress hint; if the network refuses, offers to dial it instead. */
    private fun runCode(code: String, done: (Boolean) -> Unit) {
        val progress = MaterialAlertDialogBuilder(this).setMessage(R.string.cf_working)
            .setCancelable(false).show()
        SupplementaryServices.run(this, subId, code) { r ->
            progress.dismiss()
            if (r.ok) {
                done(true)
                if (r.message.isNotBlank()) {
                    MaterialAlertDialogBuilder(this).setTitle(R.string.cf_result_title)
                        .setMessage(r.message).setPositiveButton(android.R.string.ok, null).show()
                }
            } else {
                done(false)
                MaterialAlertDialogBuilder(this).setTitle(R.string.cf_failed_title)
                    .setMessage(R.string.cf_failed_message)
                    .setPositiveButton(R.string.cf_dial) { _, _ -> makeCall(code) }
                    .setNegativeButton(android.R.string.cancel, null).show()
            }
        }
    }
}
