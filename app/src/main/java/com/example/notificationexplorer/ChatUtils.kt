package com.example.notificationexplorer

import android.util.Log

object ChatUtils {

    /**
     * Cleans titles by removing invisible Unicode characters, LRM/RLM marks,
     * and WhatsApp-specific suffixes like "(5 messages)".
     */
    fun cleanConversationTitle(title: String?): String? {
        if (title == null) return null
        
        // 1. Remove common invisible Unicode characters and Directional Formatting
        // Includes: LRM, RLM, ZWSP, ZWNJ, ZWJ, BOM, LRE, RLE, PDF, LRO, RLO
        val troublemakers = Regex("""[\u200B-\u200D\uFEFF\u200E\u200F\u202A-\u202E]""")
        var cleaned = title.replace(troublemakers, "")

        // 2. Strip WhatsApp/Telegram group sender suffix: "Group Name: SenderName"
        // e.g. "سمپاد بندر: Mreza" → "سمپاد بندر"
        // Only strip the suffix if there is content before the colon (avoid stripping
        // titles that are *entirely* a "Key: Value" pair like some system notifications).
        val colonIdx = cleaned.indexOf(':')
        if (colonIdx > 0) {
            val before = cleaned.substring(0, colonIdx).trim()
            if (before.isNotBlank()) {
                cleaned = before
            }
        }

        // 3. Strip message count suffixes: "(12 messages)", "(2)", "[5]", etc.
        cleaned = cleaned.replace(Regex("""\s*\([0-9\u0660-\u0669\u06F0-\u06F9]+(\s+messages?)?\)\s*$"""), "")
        cleaned = cleaned.replace(Regex("""\s*\[[0-9\u0660-\u0669\u06F0-\u06F9]+\]\s*$"""), "")
        
        // 4. For Teams: strip " in GroupName" or " on TeamName" if needed? 
        // Actually Teams puts sender name as title. We just want to ensure trailing numbers are gone.

        // 5. Normalize whitespace
        cleaned = cleaned.trim().replace(Regex("""\s+"""), " ")

        return cleaned.ifBlank { null }
    }

    /**
     * Escapes a string for logging, converting non-printable characters to \uXXXX format.
     * Useful for spotting invisible characters in Logcat.
     */
    fun escapeString(str: String?): String {
        if (str == null) return "null"
        val sb = StringBuilder()
        for (char in str) {
            val code = char.code
            if (code in 32..126) {
                sb.append(char)
            } else {
                sb.append("\\u%04X".format(code))
            }
        }
        return sb.toString()
    }
}
