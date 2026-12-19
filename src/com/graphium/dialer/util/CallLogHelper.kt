package com.graphium.dialer.util

import android.content.Context
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.BlockedNumberContract
import com.graphium.dialer.ui.adapter.CallLogEntry
import com.graphium.dialer.ui.adapter.CallLogItem
import java.util.concurrent.ConcurrentHashMap // Added for caching

object CallLogHelper {

    // Cache for contact details to reduce redundant lookups
    private val contactCache = ConcurrentHashMap<String, Pair<String?, String?>>()

    fun fetchCallLogs(context: Context, numberFilter: String? = null): List<CallLogEntry> {
        val list = mutableListOf<CallLogEntry>()
        val uniqueNumbers = mutableSetOf<String>()

        val selection = if (numberFilter != null) "${CallLog.Calls.NUMBER} = ?" else null
        val selectionArgs = if (numberFilter != null) arrayOf(numberFilter) else null

        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.CACHED_PHOTO_URI,
            CallLog.Calls.DURATION
        )

        val cursor = try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection, // Use specific projection
                selection,
                selectionArgs,
                "${CallLog.Calls.DATE} DESC"
            )
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }

        cursor?.use {
            val idIndex = it.getColumnIndex(CallLog.Calls._ID)
            val nameIndex = it.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val numberIndex = it.getColumnIndex(CallLog.Calls.NUMBER)
            val typeIndex = it.getColumnIndex(CallLog.Calls.TYPE)
            val dateIndex = it.getColumnIndex(CallLog.Calls.DATE)
            val photoIndex = it.getColumnIndex(CallLog.Calls.CACHED_PHOTO_URI)
            val durationIndex = it.getColumnIndex(CallLog.Calls.DURATION)

            var count = 0
            while (it.moveToNext() && count < 100) { // Limit to 100 entries for performance
                val numberStr = it.getString(numberIndex)
                val cachedName = it.getString(nameIndex)
                val cachedPhotoUri = it.getString(photoIndex)
                val duration = it.getLong(durationIndex)

                list.add(
                    CallLogEntry(
                        id = it.getLong(idIndex),
                        name = cachedName,
                        number = numberStr ?: "",
                        type = it.getInt(typeIndex),
                        date = it.getLong(dateIndex),
                        photoUri = cachedPhotoUri,
                        duration = duration
                    )
                )

                if (!numberStr.isNullOrEmpty()) {
                    uniqueNumbers.add(numberStr)
                }
                count++
            }
        }

        // Batch lookup for contacts and update call log entries
        val contactDetails = fetchContactDetailsForNumbers(context, uniqueNumbers)

        val updatedList = list.map { entry ->
            val details = contactCache[entry.number] ?: contactDetails[entry.number]

            // Prioritize fetched contact details over cached call log entries if available
            // Also, update cache for future use
            if (details != null) {
                contactCache[entry.number] = details // Cache for next time
                entry.copy(
                    name = details.first ?: entry.name, // Use contact name if available, otherwise cached name
                    photoUri = details.second ?: entry.photoUri // Use contact photo URI if available, otherwise cached photo URI
                )
            } else {
                entry
            }
        }

        // Check blocked numbers in batch if possible, or individually outside the main loop
        val blockedNumbersMap = mutableMapOf<String, Boolean>()
        uniqueNumbers.forEach { num ->
            blockedNumbersMap[num] = isNumberBlocked(context, num)
        }

        return updatedList.map { entry ->
            entry.copy(isBlocked = blockedNumbersMap[entry.number] ?: false)
        }
    }

    private fun fetchContactDetailsForNumbers(context: Context, numbers: Set<String>): Map<String, Pair<String?, String?>> {
        if (numbers.isEmpty()) return emptyMap()

        val contactDetailsMap = mutableMapOf<String, Pair<String?, String?>>()
        // Build a selection clause for multiple numbers: "NUMBER IN (?, ?, ?)"
        val selection = "${ContactsContract.CommonDataKinds.Phone.NUMBER} IN (${numbers.joinToString { "?" }})"
        val selectionArgs = numbers.toTypedArray()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI
        )

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val photoUriIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)

            while (cursor.moveToNext()) {
                val number = cursor.getString(numberIndex)
                val name = cursor.getString(nameIndex)
                val photoUri = cursor.getString(photoUriIndex)
                if (number != null) {
                    contactDetailsMap[number] = Pair(name, photoUri)
                }
            }
        }
        return contactDetailsMap
    }

    /**
     * Groups [logs] under Today / Yesterday / Older. With [aggregate], consecutive calls of the
     * same number and type become one entry with a count (the Recents list); without it every
     * call is its own entry (the call history of a contact).
     */
    fun groupCallLogs(logs: List<CallLogEntry>, aggregate: Boolean = true): List<CallLogItem> {
        if (logs.isEmpty()) return emptyList()

        val groupedItems = mutableListOf<CallLogItem>()
        var currentCategory = ""
        val aggregatedLogs = mutableListOf<CallLogEntry>()

        // First pass: Aggregate consecutive calls from the same number/type
        for (log in logs) {
            val category = when {
                android.text.format.DateUtils.isToday(log.date) -> "Today"
                isYesterday(log.date) -> "Yesterday"
                else -> "Older"
            }

            if (aggregate && aggregatedLogs.isNotEmpty()) {
                val last = aggregatedLogs.last()
                val lastCategory = when {
                    android.text.format.DateUtils.isToday(last.date) -> "Today"
                    isYesterday(last.date) -> "Yesterday"
                    else -> "Older"
                }

                if (last.number == log.number && last.type == log.type && category == lastCategory) {
                    // Increment count for existing entry
                    aggregatedLogs[aggregatedLogs.size - 1] = last.copy(count = last.count + 1)
                    continue
                }
            }
            // Add new entry
            aggregatedLogs.add(log.copy(count = 1)) // Initialize count to 1
        }

        // Second pass: Add headers and aggregated entries
        for (log in aggregatedLogs) {
            val category = when {
                android.text.format.DateUtils.isToday(log.date) -> "Today"
                isYesterday(log.date) -> "Yesterday"
                else -> "Older"
            }

            if (category != currentCategory) {
                groupedItems.add(CallLogItem.Header(category))
                currentCategory = category
            }
            groupedItems.add(CallLogItem.Entry(log))
        }
        return groupedItems
    }

    private fun isYesterday(whenMillis: Long): Boolean {
        return android.text.format.DateUtils.isToday(whenMillis + android.text.format.DateUtils.DAY_IN_MILLIS)
    }

    fun deleteCallLog(context: Context, id: Long) {
        try {
            context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID} = ?",
                arrayOf(id.toString())
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun clearHistoryForNumber(context: Context, number: String) {
        try {
            context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls.NUMBER} = ?",
                arrayOf(number)
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun blockNumber(context: Context, number: String) {
        try {
            val values = android.content.ContentValues().apply {
                put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number)
            }
            context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun unblockNumber(context: Context, number: String) {
        try {
            context.contentResolver.delete(
                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                "${BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER} = ?",
                arrayOf(number)
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun isNumberBlocked(context: Context, number: String): Boolean {
        try {
            val cursor = context.contentResolver.query(
                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                arrayOf(BlockedNumberContract.BlockedNumbers.COLUMN_ID),
                "${BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER} = ?",
                arrayOf(number),
                null
            )
            cursor?.use {
                return it.count > 0
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return false
    }
}
