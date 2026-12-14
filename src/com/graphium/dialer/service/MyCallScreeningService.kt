package com.graphium.dialer.service

import android.content.Context
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import com.graphium.dialer.util.ContactHelper

/**
 * Service to filter incoming calls.
 * Requires being set as the default "Caller ID & Spam" app.
 */
class MyCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val handle = callDetails.handle
        val number = handle?.schemeSpecificPart ?: ""
        
        val rules = com.graphium.dialer.ui.activity.settings.Rules(this)
        var shouldBlock = false
        val unlocked = com.graphium.dialer.util.Prefs.isUserUnlocked(this)

        // 1. The block list (System BlockedNumberContract): always blocked.
        if (number.isNotBlank()) {
            shouldBlock = ContactHelper.isNumberBlocked(this, number)
        }

        // 2. The rules, with their exceptions.
        if (!shouldBlock) {
            val hPresentation = callDetails.handlePresentation
            val nPresentation = try {
                callDetails.callerDisplayNamePresentation
            } catch (e: Exception) {
                TelecomManager.PRESENTATION_ALLOWED
            }
            // Restricted, unknown or payphone presentation, or no usable number at all.
            val hidden = hPresentation != TelecomManager.PRESENTATION_ALLOWED ||
                nPresentation != TelecomManager.PRESENTATION_ALLOWED ||
                handle == null || number.isBlank() || isUnidentifiedKeyword(number)
            // Contacts can't be read before the first unlock after a reboot: then nobody
            // looks like a contact, so the contact rules don't apply.
            val isContact = !hidden && unlocked && ContactHelper.getContactName(this, number) != null

            val matches = (rules.blockHidden && hidden) ||
                (rules.blockUnknown && (hidden || (unlocked && !isContact))) ||
                (!hidden && rules.matchesPattern(number))

            if (matches && !(rules.allowContacts && isContact)) {
                val now = System.currentTimeMillis()
                if (!hidden && rules.allowRepeat && rules.recentlyBlocked(number, now)) {
                    shouldBlock = false // calling again within minutes: let it ring
                } else {
                    shouldBlock = true
                    if (!hidden) rules.rememberBlocked(number, now)
                }
            }
        }

        val response = if (shouldBlock && rules.silence) {
            // Rings silently: shows in the log and the notification, nothing sounds.
            CallScreeningService.CallResponse.Builder()
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSilenceCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build()
        } else if (shouldBlock) {
            CallScreeningService.CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false) // Always keep in log so user can see what was blocked
                .setSkipNotification(true)
                .build()
        } else {
            CallScreeningService.CallResponse.Builder()
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build()
        }

        respondToCall(callDetails, response)
    }

    private fun isUnidentifiedKeyword(number: String): Boolean {
        val lower = number.lowercase().trim()
        val unidentifiedKeywords = listOf(
            "private", "anonymous", "hidden", "unknown", "restricted",
            "no caller id", "unavailable", "0", "-1", "-2", "none", "null", "no number", "p"
        )
        // Match keywords or check if the string has no digits/dialable chars
        return lower in unidentifiedKeywords || (number.isNotEmpty() && number.none { it.isDigit() || it == '+' || it == '*' || it == '#' })
    }
}
