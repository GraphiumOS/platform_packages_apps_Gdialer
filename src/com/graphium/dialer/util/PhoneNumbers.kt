package com.graphium.dialer.util

/** Compares phone numbers however they are written: spaces, dashes, brackets, +91, 0091... */
object PhoneNumbers {
    /** Numbers with fewer digits than this are not compared (short codes, extensions). */
    const val MIN_DIGITS = 6

    /** Digits of a national number; longer numbers carry a country code in front of them. */
    private const val NATIONAL_DIGITS = 10

    /**
     * The same key for "12345 67890", "1234567890", "+91 12345-67890" and "0091 1234567890":
     * the digits only, without a leading 00, and the last ten if there are more. Null if the
     * number is too short to compare.
     */
    fun key(number: String?): String? {
        var digits = (number ?: "").filter { it.isDigit() }
        if (digits.startsWith("00")) digits = digits.drop(2)
        if (digits.length < MIN_DIGITS) return null
        return digits.takeLast(NATIONAL_DIGITS)
    }
}
