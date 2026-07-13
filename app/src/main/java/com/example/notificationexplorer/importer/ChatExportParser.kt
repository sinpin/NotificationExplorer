package com.example.notificationexplorer.importer

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Parses the .txt / .zip file produced by WhatsApp's own
 * "Chat → More → Export chat" feature (with or without media).
 *
 * **Why this is the best non-root import method:**
 * WhatsApp encrypts its internal SQLite database with a key that is stored in
 * a system-protected location.  Without root, there is no supported way to
 * decrypt msgstore.db.  The official "Export chat" is the only path that
 * WhatsApp intentionally exposes.  Limitations:
 *   • WhatsApp caps exports at the most recent ~40,000 messages per chat.
 *   • "Without media" exports replace attachments with "(file attached)" or
 *     "<attached: filename>" placeholder text — those placeholders are saved
 *     as TEXT messages with a note, not as actual media.
 *   • Date/time formatting varies by device locale and WhatsApp version;
 *     we try ~20 patterns and fall back to synthetic ordering if none match.
 *
 * No root, no third-party APK, no ADB backup required.
 */
object ChatExportParser {

    private const val TAG = "ChatExportParser"

    /** Pattern for WhatsApp dash-format:  "12/31/23, 4:05 PM - Sender: body" or "12/31/23, 4:05 p.m. - Sender: body" */
    private val LINE_REGEX_DASH = Regex(
        """^(\d{1,4}[/.-]\d{1,2}[/.-]\d{1,4})[,\s]*(\d{1,2}:\d{2}(?::\d{2})?(?:\s?[APap]\.?[Mm]\.?)?)\s+-\s+([^:]+):\s+(.*)$"""
    )

    /** Pattern for bracket-format used in some locales: "[12/31/23, 4:05 PM] Sender: body" or "[12/31/23, 4:05 p.m.] Sender: body" */
    private val LINE_REGEX_BRACKET = Regex(
        """^\[(\d{1,4}[/.-]\d{1,2}[/.-]\d{1,4})[,\s]*(\d{1,2}:\d{2}(?::\d{2})?(?:\s?[APap]\.?[Mm]\.?)?)]\s+([^:]+):\s+(.*)$"""
    )

    /** Year-first pattern used in some Asian locales: "2023/12/31, 16:05 - Sender: body" or "2023/12/31, 4:05 p.m. - Sender: body" */
    private val LINE_REGEX_YEAR_FIRST = Regex(
        """^(\d{4}[/.-]\d{1,2}[/.-]\d{1,2})[,\s]*(\d{1,2}:\d{2}(?::\d{2})?(?:\s?[APap]\.?[Mm]\.?)?)\s+-\s+([^:]+):\s+(.*)$"""
    )

    /** Android WhatsApp sometimes uses "attached: filename" inside angle brackets. */
    private val ATTACHMENT_REGEX = Regex("""<attached:\s*(.+?)>""", RegexOption.IGNORE_CASE)

    /** 
     * "File attached" placeholder for txt-only exports. 
     * Supports multiple locales (English, Portuguese, Spanish, German, French).
     */
    private val FILE_ATTACHED_REGEX = Regex(
        """^(.+?)\s+\((?:file attached|arquivo anexado|archivo adjunto|Datei angefügt|fichier joint)\)$""", 
        RegexOption.IGNORE_CASE
    )

    /** Media-omitted placeholders → maps to our message type. */
    private val OMITTED_MARKERS = listOf(
        // English
        "image omitted" to "IMAGE",
        "photo omitted" to "IMAGE",
        "video omitted" to "VIDEO",
        "gif omitted" to "IMAGE",
        "sticker omitted" to "STICKER",
        "audio omitted" to "AUDIO",
        "voice message omitted" to "AUDIO",
        "ptt omitted" to "AUDIO",
        "document omitted" to "DOCUMENT",
        "media omitted" to "DOCUMENT",
        "contact card omitted" to "DOCUMENT",
        "location" to "DOCUMENT",

        // Portuguese (BR)
        "arquivo omitido" to "DOCUMENT",
        "imagem omitida" to "IMAGE",
        "vídeo omitido" to "VIDEO",
        "figurinha omitida" to "STICKER",
        "áudio omitido" to "AUDIO",

        // Spanish
        "archivo omitido" to "DOCUMENT",
        "imagen omitida" to "IMAGE",
        "video omitido" to "VIDEO",
        "sticker omitido" to "STICKER",
        "audio omitido" to "AUDIO",

        // German
        "bild weggelassen" to "IMAGE",
        "video weggelassen" to "VIDEO",
        "sticker weggelassen" to "STICKER",
        "audio weggelassen" to "AUDIO",
        "dokument weggelassen" to "DOCUMENT"
    )

    /** System-generated event lines that should be silently discarded. */
    private val SYSTEM_LINE_PATTERNS = listOf(
        // English
        "messages and calls are end-to-end encrypted",
        "message timer is on",
        "changed the group description",
        "changed the subject",
        "added you",
        "removed you",
        "left",
        "joined using this group",
        "created group",
        "changed this group",
        "you're now an admin",
        "security code changed",
        "tap to learn more",
        "missed voice call",
        "missed video call",
        "business account",
        "this business can now contact you",
        "you blocked this contact",
        "you unblocked this contact",

        // Portuguese (BR)
        "as mensagens e as chamadas são protegidas com a criptografia",
        "mudou a descrição do grupo",
        "mudou o assunto",
        "adicionou você",
        "removeu você",
        "saiu",
        "entrou usando o link",
        "criou o grupo",
        "agora é um administrador",

        // Spanish
        "las mensajes y llamadas están cifrados",
        "cambió la descripción del grupo",
        "cambió el asunto",
        "te añadió",
        "te eliminó",
        "salió",
        "se unió usando",
        "creó el grupo",
        "ahora eres administrador"
    )

    /**
     * Date/time patterns to try, ordered by global frequency.
     * We try all of them for every line — the first parse that succeeds wins.
     */
    private val DATE_FORMATS = listOf(
        // 24-hour, day-first
        "d/M/yy, HH:mm",
        "d/M/yyyy, HH:mm",
        "dd/MM/yyyy, HH:mm",
        "d/M/yy, HH:mm:ss",
        "d/M/yyyy, HH:mm:ss",
        // 12-hour, day-first
        "d/M/yy, h:mm a",
        "d/M/yyyy, h:mm a",
        "dd/MM/yyyy, h:mm a",
        // 24-hour, month-first (US style)
        "M/d/yy, HH:mm",
        "M/d/yyyy, HH:mm",
        // 12-hour, month-first
        "M/d/yy, h:mm a",
        "M/d/yyyy, h:mm a",
        // Year-first
        "yyyy/M/d, HH:mm",
        "yyyy/MM/dd, HH:mm",
        "yyyy-M-d, HH:mm",
        // Dot-separated (common in European locales)
        "d.M.yy, HH:mm",
        "d.M.yyyy, HH:mm",
        // Bracket-style uses same date part formats
        "d/M/yy, h:mm:ss a",
        "M/d/yy, h:mm:ss a"
    )

    fun parse(context: Context, uri: Uri, fileName: String?): ParsedChat {
        Log.i(TAG, "Parsing file: $fileName")
        val isZip = fileName?.endsWith(".zip", ignoreCase = true) == true
        val isJson = fileName?.endsWith(".json", ignoreCase = true) == true
        val result = if (isZip) parseZip(context, uri, fileName)
        else if (isJson) parseJson(context, uri, fileName)
        else parseTxt(context, uri, fileName)
        Log.i(TAG, "Parsed ${result.messages.size} messages from $fileName")
        return result
    }

    private fun parseJson(context: Context, uri: Uri, fileName: String?): ParsedChat {
        Log.i(TAG, "Parsing as JSON: $fileName")
        val jsonStr = context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: "{}"
        
        return try {
            val root = org.json.JSONObject(jsonStr)
            val title = root.optString("chatTitle", null) 
                ?: root.optString("name", null) 
                ?: fileName ?: "Imported Chat"
            
            val messages = mutableListOf<ParsedMessage>()
            val participants = mutableSetOf<String>()
            
            val msgsArray = root.optJSONArray("messages")
            if (msgsArray != null) {
                for (i in 0 until msgsArray.length()) {
                    val msgObj = msgsArray.optJSONObject(i) ?: continue
                    val sender = msgObj.optString("sender", null) 
                        ?: msgObj.optString("from", null) 
                        ?: "Unknown"
                    
                    // Sometimes 'text' in Telegram is an array of format entities, just extract string loosely if needed.
                    // For now, optString handles primitives.
                    var text = msgObj.optString("messageText", null)
                    if (text.isNullOrBlank()) {
                        val textRaw = msgObj.opt("text")
                        if (textRaw is String) {
                            text = textRaw
                        } else if (textRaw is org.json.JSONArray) {
                            // Extract plain string from formatted text parts
                            val sb = StringBuilder()
                            for (j in 0 until textRaw.length()) {
                                val part = textRaw.opt(j)
                                if (part is String) sb.append(part)
                                else if (part is org.json.JSONObject) sb.append(part.optString("text", ""))
                            }
                            text = sb.toString()
                        }
                    }
                    if (text.isNullOrBlank()) text = null
                    
                    var timestamp = msgObj.optLong("postTime", 0L)
                    if (timestamp == 0L) timestamp = msgObj.optLong("timestamp", 0L)
                    if (timestamp == 0L) {
                        val dateUnixStr = msgObj.optString("date_unixtime", null)
                        if (dateUnixStr != null) {
                            timestamp = (dateUnixStr.toLongOrNull() ?: 0L) * 1000L
                        }
                    }
                    // Fallback timestamp
                    if (timestamp == 0L) {
                        timestamp = System.currentTimeMillis() - ((msgsArray.length() - i) * 1000L)
                    }
                    
                    participants.add(sender)
                    messages.add(ParsedMessage(
                        sender = sender,
                        text = text,
                        timestamp = timestamp,
                        messageType = "TEXT"
                    ))
                }
            }
            
            ParsedChat(
                suggestedTitle = title,
                messages = messages,
                participants = participants.toList()
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse JSON", e)
            ParsedChat(fileName ?: "Imported Chat", emptyList(), emptyList())
        }
    }

    private fun parseTxt(context: Context, uri: Uri, fileName: String?): ParsedChat {
        Log.i(TAG, "Parsing as TXT: $fileName")
        val lines = context.contentResolver.openInputStream(uri)?.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readLines()
        } ?: emptyList()
        Log.i(TAG, "Read ${lines.size} lines from file")
        return buildChat(lines, emptyMap(), fileName)
    }

    private fun parseZip(context: Context, uri: Uri, fileName: String?): ParsedChat {
        Log.i(TAG, "Parsing as ZIP: $fileName")
        var chatLines: List<String> = emptyList()
        val mediaDir = File(context.filesDir, "wa_media").apply { mkdirs() }
        val savedMedia = mutableMapOf<String, String>()

        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val entryName = File(entry.name).name
                        if (entryName.endsWith(".txt", ignoreCase = true)) {
                            // Read the text file without closing the ZipInputStream.
                            chatLines = zip.bufferedReader(Charsets.UTF_8).readLines()
                            Log.i(TAG, "Found text file in ZIP: $entryName with ${chatLines.size} lines")
                        } else {
                            // Save every other file as potential media attachment.
                            val outFile = File(
                                mediaDir,
                                "import_${System.currentTimeMillis()}_$entryName"
                            )
                            outFile.outputStream().use { out -> zip.copyTo(out) }
                            savedMedia[entryName] = outFile.absolutePath
                            Log.d(TAG, "Saved media: $entryName -> ${outFile.absolutePath}")
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        Log.i(TAG, "ZIP contains ${chatLines.size} lines and ${savedMedia.size} media files")
        return buildChat(chatLines, savedMedia, fileName)
    }

    private fun buildChat(
        lines: List<String>,
        savedMedia: Map<String, String>,
        fileName: String?
    ): ParsedChat {
        val messages = mutableListOf<ParsedMessage>()
        var lastIndex = -1
        // Synthetic timestamp sequence used when we cannot parse the date.
        var syntheticTime = System.currentTimeMillis() - lines.size * 1000L
        var regexMatches = 0
        var systemLinesSkipped = 0
        var emptyLinesSkipped = 0

        for ((lineIdx, rawLine) in lines.withIndex()) {
            // Strip Unicode directional marks (LTR/RTL) common in WA exports.
            val line = rawLine
                .replace("\u200E", "").replace("\u200F", "")
                .replace("\u202A", "").replace("\u202C", "")
                .trim()
            if (line.isEmpty()) {
                emptyLinesSkipped++
                continue
            }

            val match = LINE_REGEX_DASH.find(line)
                ?: LINE_REGEX_BRACKET.find(line)
                ?: LINE_REGEX_YEAR_FIRST.find(line)

            if (match != null) {
                regexMatches++
                val (datePart, timePart, senderRaw, body) = match.destructured
                val ts = parseTimestamp(datePart, timePart) ?: syntheticTime
                syntheticTime = ts + 1

                // Skip system-generated event lines entirely.
                val lowerBody = body.lowercase()
                if (SYSTEM_LINE_PATTERNS.any { lowerBody.contains(it) }) {
                    systemLinesSkipped++
                    Log.d(TAG, "Skipped system line: $line")
                    continue
                }

                val attachmentMatch = ATTACHMENT_REGEX.find(body)
                val fileAttachedMatch = FILE_ATTACHED_REGEX.find(body)
                val omittedMatch = OMITTED_MARKERS.firstOrNull { lowerBody.contains(it.first) }

                val (text, type, originalName, savedPath) = when {
                    attachmentMatch != null -> {
                        val original = attachmentMatch.groupValues[1].trim()
                        listOf(null, inferTypeFromExtension(original), original, savedMedia[original])
                    }
                    fileAttachedMatch != null -> {
                        val original = fileAttachedMatch.groupValues[1].trim()
                        listOf(null, inferTypeFromExtension(original), original, savedMedia[original])
                    }
                    omittedMatch != null -> listOf(body, omittedMatch.second, null, null)
                    else -> listOf(body, "TEXT", null, null)
                }

                messages.add(
                    ParsedMessage(
                        sender = senderRaw.trim(),
                        text = text,
                        timestamp = ts,
                        attachmentOriginalName = originalName,
                        attachmentSavedPath = savedPath,
                        messageType = type ?: "TEXT"
                    )
                )
                lastIndex = messages.size - 1
            } else if (lastIndex >= 0) {
                // Continuation of a multi-line message body.
                val prev = messages[lastIndex]
                messages[lastIndex] = prev.copy(
                    text = ((prev.text ?: "") + "\n" + line).trim()
                )
                Log.d(TAG, "Appended continuation line to message ${lastIndex + 1}")
            } else {
                Log.d(TAG, "Line $lineIdx doesn't match any pattern and has no prior message: $line")
            }
            // Lines that don't match any pattern AND have no prior message are
            // discarded (they are typically WhatsApp's own header lines).
        }

        Log.i(TAG, "buildChat: processed ${lines.size} total lines: " +
                "$regexMatches regex matches, $systemLinesSkipped system lines, " +
                "$emptyLinesSkipped empty lines, ${messages.size} final messages")

        val participants = messages.map { it.sender }.distinct()
        val suggestedTitle = fileName
            ?.removePrefix("WhatsApp Chat with ")
            ?.removePrefix("WhatsApp-Chat mit ")      // German
            ?.removePrefix("Chat de WhatsApp con ")   // Spanish
            ?.removeSuffix(".zip")
            ?.removeSuffix(".txt")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: participants.firstOrNull()
            ?: "Imported chat"

        Log.i(TAG, "Chat title: $suggestedTitle, participants: ${participants.size}")
        return ParsedChat(suggestedTitle, messages, participants)
    }

    private fun inferTypeFromExtension(filename: String): String {
        return when (filename.substringAfterLast('.', "").lowercase()) {
            "webp" -> "STICKER"  // WhatsApp stickers in exports are webp
            "jpg", "jpeg", "png", "gif", "heic", "heif" -> "IMAGE"
            "mp4", "3gp", "mov", "avi", "mkv" -> "VIDEO"
            "opus", "mp3", "m4a", "ogg", "aac", "wav" -> "AUDIO"
            else -> "DOCUMENT"
        }
    }

    private fun parseTimestamp(datePart: String, timePart: String): Long? {
        // Normalise AM/PM spacing and dots that varies across WhatsApp locales.
        // Convert "p.m." or "P.M." to "pm", and "a.m." or "A.M." to "am"
        val normalizedTime = timePart
            .replace("\u202F", " ")
            .replace(Regex("([APap])\\.([Mm])\\."), "$1$2")  // p.m. -> pm
            .trim()
        val normalizedDate = datePart.replace(".", "/").replace("-", "/")
        for (pattern in DATE_FORMATS) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.isLenient = false
                val parsed = sdf.parse("$normalizedDate, $normalizedTime")
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return null
    }
}
