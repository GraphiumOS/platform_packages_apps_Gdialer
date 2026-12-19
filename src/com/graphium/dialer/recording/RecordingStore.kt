package com.graphium.dialer.recording

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.telephony.PhoneNumberUtils
import android.util.Log
import androidx.core.content.FileProvider
import com.chiller3.bcr.RecorderController
import com.chiller3.bcr.output.OutputFile
import com.graphium.dialer.util.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Index of the recordings BCR's engine saved, by call: the call log finds a call's recording
 * here. The files are where BCR put them (its output directory and filename template).
 * Device-protected storage: recordings complete before the first unlock too.
 */
object RecordingStore {
    private const val TAG = "RecordingStore"
    private const val PREFS = "recording_index"
    private const val KEY_ENTRIES = "entries"
    const val FILE_PROVIDER_AUTHORITY = "com.graphium.dialer.recordings"

    /** A call log entry's date is the call's creation time, give or take. */
    private const val MATCH_TOLERANCE_MS = 3000L

    data class Recording(
        val uri: Uri,
        val callTime: Long,
        val incoming: Boolean,
        val number: String,
        val additionalUris: List<Uri>,
    )

    @Volatile
    private var cache: List<Recording>? = null
    private val durations = ConcurrentHashMap<String, Long>()

    private fun prefs(context: Context) = Prefs.get(context, PREFS)

    private fun load(context: Context): MutableList<Recording> {
        val json = prefs(context).getString(KEY_ENTRIES, null) ?: return mutableListOf()
        val array = try { JSONArray(json) } catch (e: Exception) { return mutableListOf() }
        val result = mutableListOf<Recording>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val extras = o.optJSONArray("extra")
            result.add(Recording(
                Uri.parse(o.getString("uri")),
                o.getLong("time"),
                o.getBoolean("in"),
                o.getString("number"),
                (0 until (extras?.length() ?: 0)).map { Uri.parse(extras!!.getString(it)) },
            ))
        }
        return result
    }

    @Synchronized
    private fun save(context: Context, list: List<Recording>) {
        val array = JSONArray()
        list.forEach { r ->
            array.put(JSONObject().apply {
                put("uri", r.uri.toString())
                put("time", r.callTime)
                put("in", r.incoming)
                put("number", r.number)
                put("extra", JSONArray(r.additionalUris.map { it.toString() }))
            })
        }
        prefs(context).edit().putString(KEY_ENTRIES, array.toString()).apply()
        cache = null
    }

    @Synchronized
    fun add(
        context: Context,
        callInfo: RecorderController.CallInfo,
        file: OutputFile,
        additionalFiles: List<OutputFile>,
    ) {
        val list = load(context)
        list.add(Recording(file.uri, callInfo.creationTime, callInfo.incoming, callInfo.number,
            additionalFiles.map { it.uri }))
        save(context, list)
    }

    /**
     * All recordings, newest first; those deleted outside Gdialer (for example with BCR's
     * notification, or by retention) are dropped from the index.
     */
    @Synchronized
    fun list(context: Context): List<Recording> {
        cache?.let { return it }
        val all = load(context)
        val existing = all.filter { exists(context, it.uri) }
        if (existing.size != all.size) save(context, existing)
        return existing.sortedByDescending { it.callTime }.also { cache = it }
    }

    /**
     * The index as saved, newest first, without checking that the files still exist: cheap
     * enough for binding call log rows on the main thread (no file or SAF queries). A recording
     * deleted elsewhere is dropped by [list] when the recordings are opened.
     */
    @Synchronized
    private fun snapshot(context: Context): List<Recording> =
        cache ?: try {
            load(context).sortedByDescending { it.callTime }
        } catch (e: Exception) {
            Log.w(TAG, "Can't read the recording index", e)
            emptyList()
        }

    fun forNumber(context: Context, number: String): List<Recording> =
        snapshot(context).filter { sameNumber(it.number, number) }

    /** The recording of the call a call log entry (date, number) describes, if any. */
    fun forCall(context: Context, callDate: Long, number: String): Recording? =
        snapshot(context).firstOrNull {
            Math.abs(it.callTime - callDate) <= MATCH_TOLERANCE_MS && sameNumber(it.number, number)
        }

    /** The indexed recording saved at [uri], if any. */
    fun forUri(context: Context, uri: Uri): Recording? =
        snapshot(context).firstOrNull { it.uri == uri }

    private fun sameNumber(a: String, b: String): Boolean {
        val na = a.replace(Regex("[^0-9+*#]"), "")
        val nb = b.replace(Regex("[^0-9+*#]"), "")
        return na == nb || (na.isNotEmpty() && nb.isNotEmpty() && PhoneNumberUtils.compare(na, nb))
    }

    private fun exists(context: Context, uri: Uri): Boolean = try {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            File(uri.path!!).exists()
        } else {
            context.contentResolver.query(uri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
                ?.use { it.moveToFirst() } == true
        }
    } catch (e: Exception) {
        false
    }

    private fun deleteUri(context: Context, uri: Uri): Boolean = try {
        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            File(uri.path!!).delete()
        } else {
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        }
    } catch (e: Exception) {
        Log.w(TAG, "Can't delete a recording file", e)
        false
    }

    /** Deletes the recording and its additional files (metadata, log), as BCR's notification. */
    @Synchronized
    fun delete(context: Context, recording: Recording): Boolean {
        val deleted = deleteUri(context, recording.uri)
        recording.additionalUris.forEach { deleteUri(context, it) }
        save(context, load(context).filter { it.uri != recording.uri })
        return deleted
    }

    /**
     * Renames the audio file of the recording (the extension stays) and updates the index.
     * Returns false when the new name is empty, already used, or the file can't be renamed.
     */
    @Synchronized
    fun rename(context: Context, recording: Recording, newBaseName: String): Boolean {
        val clean = newBaseName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (clean.isEmpty()) return false
        val oldName = try {
            context.contentResolver.query(recording.uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: Exception) { null } ?: recording.uri.lastPathSegment?.substringAfterLast('/')
            ?: return false
        val extension = oldName.substringAfterLast('.', "")
        val newName = if (extension.isEmpty()) clean else "$clean.$extension"
        if (newName == oldName) return true
        val newUri: Uri? = try {
            if (recording.uri.scheme == ContentResolver.SCHEME_FILE) {
                val file = File(recording.uri.path!!)
                val target = File(file.parentFile, newName)
                if (target.exists() || !file.renameTo(target)) null else Uri.fromFile(target)
            } else {
                DocumentsContract.renameDocument(context.contentResolver, recording.uri, newName)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Can't rename a recording file", e)
            null
        }
        if (newUri == null) return false
        save(context, load(context).map { if (it.uri == recording.uri) it.copy(uri = newUri) else it })
        return true
    }

    /** A URI other apps can read with a grant. */
    fun shareUri(context: Context, recording: Recording): Uri =
        if (recording.uri.scheme == ContentResolver.SCHEME_FILE) {
            FileProvider.getUriForFile(context, FILE_PROVIDER_AUTHORITY, File(recording.uri.path!!))
        } else {
            recording.uri
        }

    fun mimeType(context: Context, recording: Recording): String =
        context.contentResolver.getType(shareUri(context, recording)) ?: "audio/*"

    fun durationMs(context: Context, recording: Recording): Long {
        val key = recording.uri.toString()
        durations[key]?.let { return it }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, recording.uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            retriever.release()
        }.also { durations[key] = it }
    }
}
