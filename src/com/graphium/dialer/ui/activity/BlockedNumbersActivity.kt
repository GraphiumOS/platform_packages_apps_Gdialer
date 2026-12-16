package com.graphium.dialer.ui.activity

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.BlockedNumberContract
import android.view.View
import android.widget.EditText
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.graphium.dialer.databinding.ActivityBlockedNumbersBinding
import com.graphium.dialer.R
import com.graphium.dialer.ui.adapter.BlockedNumbersAdapter
import com.graphium.dialer.util.ContactHelper
import android.os.Build

class BlockedNumbersActivity : AppCompatActivity() {

    private var _binding: ActivityBlockedNumbersBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: BlockedNumbersAdapter

    private val requestRoleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // After returning from DefaultPhoneActivity, re-check permissions and load
        checkPermissionsAndLoad()
    }

    private val contactPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val numbers = result.data?.getStringArrayListExtra("selected_numbers")
            numbers?.forEach { number ->
                ContactHelper.blockNumber(this, number)
            }
            loadBlockedNumbers()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        _binding = ActivityBlockedNumbersBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left,systemBars.top,systemBars.right,systemBars.bottom)
            insets
        }

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        setupRecyclerView()
        setupListeners()
        checkPermissionsAndLoad()
        setupUnknownBlocking()
    }

    override fun onDestroy() {
        super.onDestroy()
        _binding = null
    }

    private fun setupRecyclerView() {
        adapter = BlockedNumbersAdapter(emptyList()) { number ->
            showUnblockDialog(number)
        }
        binding.rvBlockedNumbers.layoutManager = LinearLayoutManager(this)
        binding.rvBlockedNumbers.adapter = adapter
    }

    private fun setupListeners() {
        binding.btnAddNumber.setOnClickListener {
            showAddNumberDialog()
        }
        binding.btnAddFromContacts.setOnClickListener {
            val intent = Intent(this, ContactPickerActivity::class.java)
            contactPickerLauncher.launch(intent)
        }
    }

    private fun checkPermissionsAndLoad() {
        if (isDefaultDialer() || isDefaultCallScreeningApp()) {
            binding.permissionNotice.visibility = View.GONE
            binding.contentLayout.visibility = View.VISIBLE
            loadBlockedNumbers()
        } else {
            binding.permissionNotice.visibility = View.VISIBLE
            binding.contentLayout.visibility = View.GONE
            showPermissionDialog()
        }
    }

    private fun isDefaultDialer(): Boolean {
        val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
        return roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
    }

    private fun isDefaultCallScreeningApp(): Boolean {
        val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
        // ROLE_CALL_SCREENING_APP is available from API 29, and minSdk is 29, so no Build.VERSION.SDK_INT check needed here.
        return roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
    }

    private fun showPermissionDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Permission Required")
            .setMessage(getString(R.string.blocked_numbers_permission_notice))
            .setPositiveButton("Go to Settings") { _, _ ->
                val intent = Intent(this, DefaultPhoneActivity::class.java)
                requestRoleLauncher.launch(intent)
            }
            .setNegativeButton("Cancel") { dialog, _ ->
                dialog.dismiss()
                finish() // Optionally close the activity if permissions are critical
            }
            .setCancelable(false)
            .show()
    }

    private fun loadBlockedNumbers() {
        val blockedNumbers = mutableListOf<String>()
        // The query itself is guarded by checkPermissionsAndLoad()
        val cursor = contentResolver.query(
            BlockedNumberContract.BlockedNumbers.CONTENT_URI,
            arrayOf(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
            null,
            null,
            null
        )
        cursor?.use {
            val index = it.getColumnIndex(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER)
            while (it.moveToNext()) {
                blockedNumbers.add(it.getString(index))
            }
        }
        val names = blockedNumbers.mapNotNull { n ->
            ContactHelper.getContactName(this, n)?.takeIf { it.isNotBlank() }?.let { n to it }
        }.toMap()
        adapter.updateData(blockedNumbers, names)
        binding.tvEmptyState.isVisible = blockedNumbers.isEmpty()
        binding.tvBlockedCount.text =
            if (blockedNumbers.isEmpty()) "Blocked numbers" else "Blocked numbers (${blockedNumbers.size})"
    }

    private fun showAddNumberDialog() {
        val context = this
        val layout = TextInputLayout(context).apply {
            hint = "Phone number"
            setPadding(40, 20, 40, 0)
        }
        val editText = TextInputEditText(context)
        layout.addView(editText)

        MaterialAlertDialogBuilder(this)
            .setTitle("Block a number")
            .setView(layout)
            .setPositiveButton("Block") { _, _ ->
                val number = editText.text.toString()
                if (number.isNotBlank()) {
                    ContactHelper.blockNumber(this, number)
                    loadBlockedNumbers()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showUnblockDialog(number: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Unblock $number?")
            .setMessage("You will receive calls and texts from this number.")
            .setPositiveButton("Unblock") { _, _ ->
                ContactHelper.unblockNumber(this, number)
                loadBlockedNumbers()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setupUnknownBlocking() {
        val prefs = com.graphium.dialer.util.Prefs.get(this, "blocking_prefs")
        binding.switchBlockUnknown.isChecked = prefs.getBoolean("block_unknown", false)
        binding.switchBlockUnknown.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("block_unknown", isChecked).apply()
        }
    }
}