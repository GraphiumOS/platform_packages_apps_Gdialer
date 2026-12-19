package com.graphium.dialer.ui.fragment

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.content.Context
import android.provider.ContactsContract
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.graphium.dialer.R
import com.graphium.dialer.ui.adapter.Contact
import com.graphium.dialer.ui.adapter.ContactListItem
import com.graphium.dialer.ui.adapter.ContactsAdapter

class ContactsFragment : Fragment() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var loader: CircularProgressIndicator
    private lateinit var emptyView: TextView
    internal var allContacts = mutableListOf<Contact>()

    private val prefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == ConfigurationsFragment.KEY_SORT_BY || key == ConfigurationsFragment.KEY_NAME_DISPLAY) {
            loadContacts()
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            loadContacts()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_contacts, container, false)
        recyclerView = view.findViewById(R.id.recycler_view_contacts)
        loader = view.findViewById(R.id.progress_loader)
        emptyView = view.findViewById(R.id.empty_view)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        checkPermissionAndLoad()
    }

    fun filter(query: String) {
        val filtered = if (query.isEmpty()) {
            allContacts
        } else {
            allContacts.filter {
                it.name.contains(query, ignoreCase = true) || 
                it.number.contains(query)
            }
        }
        updateList(filtered, query)
    }

    override fun onStart() {
        super.onStart()
        com.graphium.dialer.util.Prefs.get(requireContext(), ConfigurationsFragment.PREFS_NAME)
            .registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onStop() {
        super.onStop()
        com.graphium.dialer.util.Prefs.get(requireContext(), ConfigurationsFragment.PREFS_NAME)
            .unregisterOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onResume() {
        super.onResume()
        checkPermissionAndLoad()
    }

    private fun checkPermissionAndLoad() {
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            loadContacts()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    private fun loadContacts() {
        if (!isAdded) return
        loader.visibility = View.VISIBLE
        allContacts.clear()
        val seen = mutableSetOf<String>()

        val prefs = com.graphium.dialer.util.Prefs.get(requireContext(), ConfigurationsFragment.PREFS_NAME)
        val sortBy = prefs.getInt(ConfigurationsFragment.KEY_SORT_BY, ConfigurationsFragment.SORT_FIRST_NAME)
        val nameDisplay = prefs.getInt(ConfigurationsFragment.KEY_NAME_DISPLAY, ConfigurationsFragment.DISPLAY_FIRST_LAST)

        val namesMap = mutableMapOf<String, Pair<String?, String?>>()
        val nameCursor = requireContext().contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME
            ),
            "${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE),
            null
        )
        nameCursor?.use {
            val idIdx = it.getColumnIndex(ContactsContract.Data.CONTACT_ID)
            val firstIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME)
            val lastIdx = it.getColumnIndex(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME)
            while (it.moveToNext()) {
                val id = it.getString(idIdx)
                val first = it.getString(firstIdx)
                val last = it.getString(lastIdx)
                namesMap[id] = Pair(first, last)
            }
        }

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_ALTERNATIVE,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.SORT_KEY_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.SORT_KEY_ALTERNATIVE
        )

        val cursor = requireContext().contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            null
        )

        cursor?.use {
            val idIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val primaryNameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val altNameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_ALTERNATIVE)
            val numberIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val photoIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
            val sortKeyIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.SORT_KEY_PRIMARY)
            val sortKeyAltIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.SORT_KEY_ALTERNATIVE)

            while (it.moveToNext()) {
                val id = it.getString(idIndex) ?: ""
                val primaryName = it.getString(primaryNameIndex) ?: "Unknown"
                val altName = it.getString(altNameIndex) ?: primaryName
                val number = it.getString(numberIndex) ?: ""
                val photoUri = it.getString(photoIndex)
                val sortKey = it.getString(sortKeyIndex) ?: primaryName
                val sortKeyAlt = it.getString(sortKeyAltIndex) ?: altName
                
                val normalizedNumber = number.replace(Regex("[^0-9+]"), "")
                val key = "$id|$normalizedNumber"

                if (seen.add(key)) {
                    val namePair = namesMap[id]
                    val firstName = namePair?.first?.takeIf { it.isNotBlank() }
                    val lastName = namePair?.second?.takeIf { it.isNotBlank() }

                    val formattedName = if (nameDisplay == ConfigurationsFragment.DISPLAY_FIRST_LAST) {
                        primaryName
                    } else {
                        if (lastName != null && firstName != null) {
                            "$lastName $firstName"
                        } else if (lastName != null) {
                            lastName
                        } else if (firstName != null) {
                            firstName
                        } else {
                            altName
                        }
                    }

                    // Use SORT_KEYs for sorting but display formattedName
                    val contactSortKey = if (sortBy == ConfigurationsFragment.SORT_FIRST_NAME) sortKey else sortKeyAlt
                    allContacts.add(Contact(id, formattedName, number, photoUri, firstName, lastName, primaryName, altName, contactSortKey))
                }
            }
        }

        // Apply robust sorting using system sort keys
        allContacts.sortBy { it.sortKey.lowercase() }

        updateList(allContacts)
        loader.visibility = View.GONE
    }

    private fun updateList(contacts: List<Contact>, query: String = "") {
        if (!isAdded) return
        if (contacts.isEmpty()) {
            emptyView.visibility = View.VISIBLE
            recyclerView.visibility = View.GONE
        } else {
            emptyView.visibility = View.GONE
            recyclerView.visibility = View.VISIBLE
            val groupedList = groupContacts(contacts, query)
            recyclerView.adapter = ContactsAdapter(groupedList)
        }
    }

    private fun groupContacts(contacts: List<Contact>, query: String = ""): List<ContactListItem> {
        val result = mutableListOf<ContactListItem>()

        // Grouping while preserving the list order (which is already sorted)
        val grouped = LinkedHashMap<Char, MutableList<Contact>>()
        for (contact in contacts) {
            val firstChar = contact.sortKey.trim().firstOrNull()?.uppercaseChar() ?: '#'
            grouped.getOrPut(if (firstChar.isLetter()) firstChar else '#') { mutableListOf() }.add(contact)
        }

        for ((header, items) in grouped) {
            result.add(ContactListItem.Header(header.toString()))
            items.forEach { result.add(ContactListItem.ContactEntry(it, query)) }
        }
        return result
    }
}
