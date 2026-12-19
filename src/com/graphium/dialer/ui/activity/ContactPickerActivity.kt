package com.graphium.dialer.ui.activity

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.graphium.dialer.databinding.ActivityContactPickerBinding
import com.graphium.dialer.databinding.ItemContactPickerBinding
import com.graphium.dialer.ui.adapter.Contact

class ContactPickerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityContactPickerBinding
    private val selectedNumbers = mutableSetOf<String>()
    private var allContacts = mutableListOf<Contact>()
    private var filteredContacts = mutableListOf<Contact>()
    private val adapter = PickerAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityContactPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updatePadding(bottom = systemBars.bottom)
            binding.toolbar.updatePadding(top = systemBars.top)
            insets
        }

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.rvContacts.layoutManager = LinearLayoutManager(this)
        binding.rvContacts.adapter = adapter
        
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterContacts(s.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            loadContacts()
        }

        binding.btnDone.setOnClickListener {
            val resultIntent = Intent()
            resultIntent.putStringArrayListExtra("selected_numbers", ArrayList(selectedNumbers.toList()))
            setResult(Activity.RESULT_OK, resultIntent)
            finish()
        }
    }

    private fun filterContacts(query: String) {
        filteredContacts = if (query.isEmpty()) {
            allContacts.toMutableList()
        } else {
            allContacts.filter { 
                it.name.contains(query, ignoreCase = true) || it.number.contains(query)
            }.toMutableList()
        }
        adapter.notifyDataSetChanged()
        
        // Show/hide empty state
        binding.rvContacts.isVisible = filteredContacts.isNotEmpty()
        binding.tvEmptyContacts.isVisible = filteredContacts.isEmpty()
    }

    private fun loadContacts() {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
        )

        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY + " ASC"
        )

        cursor?.use {
            val idIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val photoIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

            while (it.moveToNext()) {
                val id = it.getString(idIndex)
                val name = it.getString(nameIndex) ?: "Unknown"
                val number = it.getString(numberIndex) ?: ""
                val photoUri = it.getString(photoIndex)
                
                if (number.isNotBlank()) {
                    allContacts.add(Contact(id, name, number, photoUri))
                }
            }
        }
        filterContacts("")
    }

    inner class PickerAdapter : RecyclerView.Adapter<PickerAdapter.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            return ViewHolder(ItemContactPickerBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val contact = filteredContacts[position]
            holder.binding.contactName.text = contact.name
            holder.binding.contactNumber.text = contact.number
            holder.binding.checkbox.isChecked = selectedNumbers.contains(contact.number)
            
            holder.itemView.setOnClickListener {
                if (selectedNumbers.contains(contact.number)) {
                    selectedNumbers.remove(contact.number)
                } else {
                    selectedNumbers.add(contact.number)
                }
                notifyItemChanged(position)
            }
        }

        override fun getItemCount() = filteredContacts.size

        inner class ViewHolder(val binding: ItemContactPickerBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
