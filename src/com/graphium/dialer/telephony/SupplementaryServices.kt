package com.graphium.dialer.telephony

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.graphium.dialer.util.Prefs

/**
 * Call forwarding and call waiting through the network's supplementary service codes, run in
 * the app (no dialer screen) so the answer can be shown, and the last known state kept per SIM.
 */
object SupplementaryServices {
    enum class Condition(val code: String, val key: String) {
        ALWAYS("21", "always"),
        BUSY("67", "busy"),
        NO_ANSWER("61", "noanswer"),
        UNREACHABLE("62", "unreachable"),
    }

    data class Result(val ok: Boolean, val message: String)

    private const val PREFS = "call_forwarding"

    fun enableCode(c: Condition, number: String, noAnswerSeconds: Int?): String =
        if (c == Condition.NO_ANSWER && noAnswerSeconds != null) {
            "*${c.code}*$number**$noAnswerSeconds#"
        } else {
            "*${c.code}*$number#"
        }

    /** Deactivates the forwarding but keeps the number registered. */
    fun disableCode(c: Condition) = "#${c.code}#"
    fun queryCode(c: Condition) = "*#${c.code}#"
    const val DISABLE_ALL = "##002#"
    const val WAITING_ON = "*43#"
    const val WAITING_OFF = "#43#"
    const val WAITING_QUERY = "*#43#"

    fun defaultSubId(): Int = SubscriptionManager.getDefaultVoiceSubscriptionId()

    /** Runs [code] on the SIM [subId]; [onResult] is called on the main thread. */
    fun run(context: Context, subId: Int, code: String, onResult: (Result) -> Unit) {
        val base = context.getSystemService(TelephonyManager::class.java)
        val tm = if (SubscriptionManager.isValidSubscriptionId(subId))
            base.createForSubscriptionId(subId) else base
        try {
            tm.sendUssdRequest(code, object : TelephonyManager.UssdResponseCallback() {
                override fun onReceiveUssdResponse(
                    telephonyManager: TelephonyManager, request: String, response: CharSequence,
                ) = onResult(Result(true, response.toString()))

                override fun onReceiveUssdResponseFailed(
                    telephonyManager: TelephonyManager, request: String, failureCode: Int,
                ) = onResult(Result(false, "Failed ($failureCode)"))
            }, Handler(Looper.getMainLooper()))
        } catch (e: SecurityException) {
            onResult(Result(false, "Permission needed"))
        } catch (e: RuntimeException) {
            onResult(Result(false, e.message ?: "Failed"))
        }
    }

    // Last known state per SIM, set when a code succeeded from here.
    private fun prefs(context: Context) = Prefs.get(context, PREFS)

    fun savedNumber(context: Context, subId: Int, c: Condition): String =
        prefs(context).getString("$subId.${c.key}.number", "") ?: ""

    fun savedEnabled(context: Context, subId: Int, c: Condition): Boolean =
        prefs(context).getBoolean("$subId.${c.key}.on", false)

    fun save(context: Context, subId: Int, c: Condition, enabled: Boolean, number: String?) {
        prefs(context).edit().apply {
            putBoolean("$subId.${c.key}.on", enabled)
            if (number != null) putString("$subId.${c.key}.number", number)
        }.apply()
    }

    fun saveAllOff(context: Context, subId: Int) {
        Condition.values().forEach { save(context, subId, it, false, null) }
    }
}
