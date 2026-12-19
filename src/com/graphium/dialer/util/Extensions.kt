package com.graphium.dialer.util

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.os.Build
import android.telecom.PhoneAccountHandle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

@SuppressLint("MissingPermission")
fun Context.getPhoneAccountHandleForSubscriptionId(subscriptionId: Int): PhoneAccountHandle? {
    val telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
    val phoneAccounts = telecomManager.callCapablePhoneAccounts
    for (handle in phoneAccounts) {
        if (handle.id == subscriptionId.toString()) {
            return handle
        }
    }
    return null
}

fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

fun Context.makeCall(number: String) {
    if (number.isBlank()) return

    if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CALL_PHONE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
        val activity = findActivity()
        if (activity is ComponentActivity) {
            ActivityCompat.requestPermissions(activity, arrayOf(android.Manifest.permission.CALL_PHONE), 101)
        } else {
            Toast.makeText(this, "Call permission required", Toast.LENGTH_SHORT).show()
        }
        return
    }

    val telecomManager = getSystemService(Context.TELECOM_SERVICE) as TelecomManager

    val prefs = com.graphium.dialer.util.Prefs.get(this, "dialer_prefs")
    val defaultSimId = prefs.getInt("default_sim_id", -1)

    val extras = Bundle()
    if (defaultSimId != -1) {
        val phoneAccountHandle = getPhoneAccountHandleForSubscriptionId(defaultSimId)
        if (phoneAccountHandle != null) {
            extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, phoneAccountHandle)
        }
    }

    val uri = Uri.parse("tel:${Uri.encode(number.trim())}")
    try {
        telecomManager.placeCall(uri, extras)
    } catch (e: Exception) {
        try {
            // Fallback to ACTION_CALL if placeCall fails (e.g., not default dialer)
            val intent = Intent(Intent.ACTION_CALL).apply {
                data = uri
                if (defaultSimId != -1) {
                    val phoneAccountHandle = getPhoneAccountHandleForSubscriptionId(defaultSimId)
                    if (phoneAccountHandle != null) {
                        putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, phoneAccountHandle)
                    }
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e2: Exception) {
            Toast.makeText(this, "Error placing call: ${e2.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
