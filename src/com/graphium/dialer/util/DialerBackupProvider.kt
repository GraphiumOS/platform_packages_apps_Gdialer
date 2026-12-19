package com.graphium.dialer.util

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process

/**
 * Lets Settings save and load the dialer settings together with the other GraphiumOS settings
 * (Settings > Graphium > Backup and restore). Only the system uid, which Settings runs as, may
 * call it.
 */
class DialerBackupProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (Binder.getCallingUid() != Process.SYSTEM_UID) {
            throw SecurityException("only the system may use this")
        }
        val ctx = context!!
        val out = Bundle()
        try {
            when {
                method == "export" -> out.putString("json", DialerBackup.export(ctx))
                method == "import" && arg != null -> {
                    val r = DialerBackup.import(ctx, arg)
                    out.putInt("applied", r.applied)
                    out.putInt("skipped", r.skipped)
                    out.putInt("failed", 0)
                }
                else -> out.putString("error", "unknown method")
            }
        } catch (e: Exception) {
            out.putString("error", e.message ?: "failed")
        }
        return out
    }

    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
