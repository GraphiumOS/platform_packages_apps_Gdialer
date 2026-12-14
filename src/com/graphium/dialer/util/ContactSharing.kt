package com.graphium.dialer.util

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.graphium.dialer.R

/**
 * Sharing a contact: as a vCard file, as plain text, or copied. The vCard of a saved
 * contact is the provider's (every field it has); an unsaved number gets a small vCard built here.
 */
object ContactSharing {
    /** A labelled value: ("Mobile", "+1 555 0100"). */
    data class Entry(val label: String, val value: String)

    /** The contact's vCard URI (keyed by the lookup key, not the id), or null. */
    fun vcardUri(context: Context, contactId: String): Uri? {
        val lookupKey = try {
            context.contentResolver.query(
                Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId),
                arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: Exception) {
            null
        } ?: return null
        return Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, lookupKey)
    }

    fun text(name: String?, phones: List<Entry>, emails: List<Entry>, addresses: List<Entry>): String =
        buildString {
            if (!name.isNullOrBlank()) append(name).append('\n')
            phones.forEach { append(it.label).append(": ").append(it.value).append('\n') }
            emails.forEach { append(it.label).append(": ").append(it.value).append('\n') }
            addresses.forEach { append(it.label).append(": ").append(it.value).append('\n') }
        }.trim()

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
        .replace("\n", "\\n")

    /** A vCard 3.0 for contacts that aren't in the provider. */
    fun vcardText(name: String?, phones: List<Entry>, emails: List<Entry>, addresses: List<Entry>): String =
        buildString {
            append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
            val n = name?.takeIf { it.isNotBlank() } ?: phones.firstOrNull()?.value ?: ""
            append("FN:").append(esc(n)).append("\r\n")
            append("N:").append(esc(n)).append(";;;;\r\n")
            phones.forEach { append("TEL;TYPE=CELL:").append(it.value).append("\r\n") }
            emails.forEach { append("EMAIL:").append(it.value).append("\r\n") }
            addresses.forEach { append("ADR:;;").append(esc(it.value)).append(";;;;\r\n") }
            append("END:VCARD\r\n")
        }

    /** Asks how to share, then does it. [vcardUri] is the provider's vCard for a saved contact. */
    fun show(
        activity: Activity,
        name: String?,
        phones: List<Entry>,
        emails: List<Entry>,
        addresses: List<Entry>,
        vcardUri: Uri?,
    ) {
        val plain = text(name, phones, emails, addresses)
        if (plain.isBlank()) {
            Toast.makeText(activity, R.string.share_nothing, Toast.LENGTH_SHORT).show()
            return
        }
        val items = arrayOf(
            activity.getString(R.string.share_as_vcard),
            activity.getString(R.string.share_as_text),
            activity.getString(R.string.share_copy),
        )
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.share_contact_title)
            .setItems(items) { _, which ->
                try {
                    when (which) {
                        0 -> shareVcard(activity, name, phones, emails, addresses, vcardUri)
                        1 -> activity.startActivity(Intent.createChooser(
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, name ?: "")
                                putExtra(Intent.EXTRA_TEXT, plain)
                            }, activity.getString(R.string.share_contact_title)))
                        else -> {
                            activity.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText(name ?: "contact", plain))
                            Toast.makeText(activity, R.string.share_copied, Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(activity, R.string.share_failed, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun shareVcard(
        activity: Activity, name: String?, phones: List<Entry>, emails: List<Entry>,
        addresses: List<Entry>, vcardUri: Uri?,
    ) {
        val intent = if (vcardUri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = ContactsContract.Contacts.CONTENT_VCARD_TYPE
                putExtra(Intent.EXTRA_STREAM, vcardUri)
                putExtra(Intent.EXTRA_SUBJECT, name ?: "")
                // The chooser and the receiving app read the vCard through this grant.
                clipData = ClipData.newRawUri("", vcardUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/x-vcard"
                putExtra(Intent.EXTRA_SUBJECT, name ?: "")
                putExtra(Intent.EXTRA_TEXT, vcardText(name, phones, emails, addresses))
            }
        }
        activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.share_contact_title)))
    }
}
