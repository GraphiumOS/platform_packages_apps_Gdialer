package com.graphium.dialer.receiver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.graphium.dialer.R

/**
 * Shows and clears the "new voicemail" notification. The system sends these broadcasts to the
 * default dialer (SHOW_VOICEMAIL_NOTIFICATION) when the carrier says that there are new voicemails.
 */
class VoicemailNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_SHOW_VOICEMAIL_NOTIFICATION) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val count = intent.getIntExtra(TelephonyManager.EXTRA_NOTIFICATION_COUNT, -1)
        val tag = intent.getParcelableExtra(
            TelephonyManager.EXTRA_PHONE_ACCOUNT_HANDLE,
            android.telecom.PhoneAccountHandle::class.java
        )?.id ?: TAG_DEFAULT

        // Zero means there are no voicemails any more.
        if (count == 0) {
            nm.cancel(tag, NOTIFICATION_ID)
            return
        }

        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.voicemail_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val title = if (count > 1) {
            context.getString(R.string.voicemail_new_multiple, count)
        } else {
            context.getString(R.string.voicemail_new_one)
        }
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_incoming)
            .setContentTitle(title)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)

        val voicemail = intent.getParcelableExtra(
            TelephonyManager.EXTRA_CALL_VOICEMAIL_INTENT, PendingIntent::class.java
        )
        if (voicemail != null) {
            builder.setContentText(context.getString(R.string.voicemail_tap_to_call))
            builder.setContentIntent(voicemail)
        } else {
            intent.getParcelableExtra(
                TelephonyManager.EXTRA_LAUNCH_VOICEMAIL_SETTINGS_INTENT, PendingIntent::class.java
            )?.let { builder.setContentIntent(it) }
        }
        nm.notify(tag, NOTIFICATION_ID, builder.build())
    }

    private companion object {
        const val CHANNEL_ID = "voicemail"
        const val NOTIFICATION_ID = 0x564d
        const val TAG_DEFAULT = "voicemail"
    }
}
