package com.graphium.dialer.util

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import com.graphium.dialer.model.CallContact

import com.graphium.dialer.model.ContactDetail
import com.graphium.dialer.model.DetailType
import com.graphium.dialer.model.FullContact

object ContactHelper {
    fun getContactName(context: Context, phoneNumber: String?): String? {
        if (phoneNumber == null) return null
        
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        
        val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
        
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            null
        }
    }
    fun getCallContact(context: Context, call: Call?): CallContact {
        val number = call?.details?.handle?.schemeSpecificPart ?: ""

        if (number.isEmpty()) {
            return CallContact("Unknown", "", "", "")
        }

        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number)
        )

        val projection = arrayOf(
            ContactsContract.PhoneLookup.DISPLAY_NAME,
            ContactsContract.PhoneLookup.PHOTO_URI,
            ContactsContract.PhoneLookup.TYPE,
            ContactsContract.PhoneLookup.LABEL
        )

        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {

                    val name = cursor.getString(0) ?: "Unknown"
                    val photoUri = cursor.getString(1) ?: ""

                    val type = cursor.getInt(2)
                    val customLabel = cursor.getString(3)

                    val label = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                        context.resources,
                        type,
                        customLabel
                    ).toString()

                    return CallContact(
                        name = name,
                        photoUri = photoUri ?: "",
                        number = number,
                        numberLabel = label
                    )
                }
            }
        } catch (_: Exception) {
            // READ_CONTACTS denied or Direct Boot before first unlock
        }

        // fallback (number not in contacts)
        return CallContact(
            name = number,
            photoUri = "",
            number = number,
            numberLabel = ""
        )
    }

    fun getFullContactDetails(context: Context, contactId: String): FullContact? {
        val details = mutableListOf<ContactDetail>()
        var name = "Unknown"
        var photoUri: String? = null

        // 1. Get Name and Photo
        val contactUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId)
        try {
            context.contentResolver.query(
                contactUri,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts.PHOTO_URI),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0) ?: "Unknown"
                    photoUri = cursor.getString(1)
                }
            }

            // 2. Get Phone Numbers. The same number saved twice (with a space or a country code,
            // or by two merged contacts) is shown once.
            val seenPhones = HashSet<String>()
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                null,
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                val numberIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)
                while (cursor.moveToNext()) {
                    val number = cursor.getString(numberIdx)
                    val type = cursor.getInt(typeIdx)
                    val label = cursor.getString(labelIdx)
                    val labelStr = ContactsContract.CommonDataKinds.Phone.getTypeLabel(context.resources, type, label).toString()
                    if (number.isNullOrBlank()) continue
                    if (!seenPhones.add(PhoneNumbers.key(number) ?: number.trim())) continue
                    details.add(ContactDetail(number, labelStr, android.R.drawable.ic_menu_call, DetailType.PHONE))
                }
            }

            // 3. Get Emails
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                null,
                "${ContactsContract.CommonDataKinds.Email.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                val addressIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.LABEL)
                while (cursor.moveToNext()) {
                    val address = cursor.getString(addressIdx)
                    val type = cursor.getInt(typeIdx)
                    val label = cursor.getString(labelIdx)
                    val labelStr = ContactsContract.CommonDataKinds.Email.getTypeLabel(context.resources, type, label).toString()
                    details.add(ContactDetail(address, labelStr, android.R.drawable.ic_dialog_email, DetailType.EMAIL))
                }
            }

            // 4. Get Postal Addresses
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.StructuredPostal.CONTENT_URI,
                null,
                "${ContactsContract.CommonDataKinds.StructuredPostal.CONTACT_ID} = ?",
                arrayOf(contactId),
                null
            )?.use { cursor ->
                val formattedIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.TYPE)
                val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.StructuredPostal.LABEL)
                while (cursor.moveToNext()) {
                    val address = cursor.getString(formattedIdx)
                    val type = cursor.getInt(typeIdx)
                    val label = cursor.getString(labelIdx)
                    val labelStr = ContactsContract.CommonDataKinds.StructuredPostal.getTypeLabel(context.resources, type, label).toString()
                    details.add(ContactDetail(address, labelStr, android.R.drawable.ic_dialog_map, DetailType.ADDRESS))
                }
            }
        } catch (_: Exception) {
            return null
        }

        return FullContact(contactId, name, photoUri, details)
    }

    fun tryFindContactIdByNumber(context: Context, number: String): String? {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val projection = arrayOf(ContactsContract.PhoneLookup._ID)
        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (e: Exception) {
            null
        }
    }

    fun blockNumber(context: Context, number: String) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                val values = android.content.ContentValues().apply {
                    put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number)
                }
                context.contentResolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun unblockNumber(context: Context, number: String) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                context.contentResolver.delete(
                    android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    "${android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER} = ?",
                    arrayOf(number)
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun isNumberBlocked(context: Context, number: String): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                return android.provider.BlockedNumberContract.isBlocked(context, number)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return false
    }

}
