package com.sinpin.notificationexplorer

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.util.Log
import java.util.Locale

object ContactUtils {
    private const val TAG = "ContactUtils"

    /**
     * Holds all resolved info about a contact.
     */
    data class ContactInfo(
        val displayName: String,   // Contact name or formatted number
        val phoneNumber: String?,  // Raw phone number from contacts db (null if unknown)
        val isKnownContact: Boolean
    )

    /**
     * Resolves a phone number or name string to a ContactInfo.
     * - If it's already a name (contains letters), returns it as-is with no phone.
     * - If it's a number, looks it up in Contacts (handles +1 vs 1 prefix normalization).
     * - Fallback: returns a formatted phone number string.
     */
    fun resolve(context: Context, rawInput: String): ContactInfo {
        if (rawInput.isBlank()) return ContactInfo("Unknown", null, false)

        // If the string contains alphabetic characters, treat it as already a name
        if (rawInput.any { it.isLetter() }) {
            return ContactInfo(rawInput.trim(), null, false)
        }

        // Strip formatting to get a normalized digit string for lookup
        val normalized = PhoneNumberUtils.normalizeNumber(rawInput) ?: rawInput.trim()

        // Try looking up the contact using the raw input (Android does own normalization)
        val contactFromRaw = lookupContactByPhone(context, rawInput)
        if (contactFromRaw != null) return contactFromRaw

        // If raw didn't work and the number doesn't start with +, try adding country code
        if (!normalized.startsWith("+") && normalized.length >= 10) {
            val withCountry = "+1$normalized".takeLast(12) // assume +1 for Canada/US
            val contactFromFull = lookupContactByPhone(context, withCountry)
            if (contactFromFull != null) return contactFromFull
        }

        // Fallback: format the number cleanly
        val formatted = formatPhoneNumber(rawInput)
        return ContactInfo(formatted, formatted, false)
    }

    /**
     * Convenience function that returns just the display name (for backwards compatibility).
     */
    fun resolveContactName(context: Context, rawInput: String): String {
        return resolve(context, rawInput).displayName
    }

    private fun lookupContactByPhone(context: Context, phone: String): ContactInfo? {
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phone)
            )
            val projection = arrayOf(
                ContactsContract.PhoneLookup.DISPLAY_NAME,
                ContactsContract.PhoneLookup.NUMBER
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val numIdx  = cursor.getColumnIndex(ContactsContract.PhoneLookup.NUMBER)
                    val name   = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    val number = if (numIdx  >= 0) cursor.getString(numIdx)  else null
                    if (!name.isNullOrBlank()) {
                        ContactInfo(name, number ?: phone, true)
                    } else null
                } else null
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing READ_CONTACTS permission.")
            null
        } catch (e: Exception) {
            Log.w(TAG, "Error looking up contact for $phone", e)
            null
        }
    }

    private fun formatPhoneNumber(rawPhone: String): String {
        return try {
            val formatted = PhoneNumberUtils.formatNumber(rawPhone, Locale.getDefault().country)
            formatted ?: rawPhone.trim()
        } catch (e: Exception) {
            rawPhone.trim()
        }
    }
}
