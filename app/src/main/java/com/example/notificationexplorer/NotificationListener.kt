package com.example.notificationexplorer

import android.app.Notification
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.notificationexplorer.db.AppDatabase
import com.example.notificationexplorer.db.MessageEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * Listens to ALL posted notifications. For WhatsApp (com.whatsapp) and
 * WhatsApp Business (com.whatsapp.w4b) it captures:
 *  - Text messages (MessagingStyle + legacy big-text / plain-text extras)
 *  - Photos / videos / voice notes / documents exposed as DataURI attachments
 *  - Stickers (image/webp DataURIs with no caption)
 *  - EXTRA_PICTURE large-image fallback
 *  - Buffered historic messages from EXTRA_HISTORIC_MESSAGES
 *  - "This message was deleted" events in many languages → tags the original
 *
 * --- Honest platform limitations ---
 * 1.  Only events that arrive while this service is running can be captured.
 *     Messages sent+deleted while the phone was powered off never reached us.
 * 2.  Deletion detection is string-matching on the notification body in whatever
 *     language the device is set to.  We include EN/PT/ES/FR/DE/AR phrases; other
 *     languages will miss the tag (original message is still saved, just untagged).
 * 3.  No root is used or required.
 */
class NotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val targetPackages = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.google.android.apps.messaging",
        "com.android.messaging",
        "com.samsung.android.messaging",
        // Phone dialers — call notifications
        "com.google.android.dialer",
        "com.android.phone",
        "com.samsung.android.incallui",
        "com.oneplus.dialer",
        "com.motorola.incallui",
        // Telegram
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.telegram.plus",
        "com.example.notificationexplorer"
    )

    companion object {
        private const val TAG = "NotificationListener"
        var connected = false
            private set
    }

    /** Lower-cased substrings that indicate a "deleted message" notification. */
    private val deletionPhrases = listOf(
        // English
        "this message was deleted",
        "you deleted this message",
        // Portuguese (BR)
        "essa mensagem foi apagada",
        "você apagou esta mensagem",
        // Spanish
        "este mensaje fue eliminado",
        "eliminaste este mensaje",
        // French
        "ce message a été supprimé",
        "vous avez supprimé ce message",
        // German
        "diese nachricht wurde gelöscht",
        "du hast diese nachricht gelöscht",
        // Arabic
        "تم حذف هذه الرسالة",
        // Italian
        "questo messaggio è stato eliminato",
        // Dutch
        "dit bericht is verwijderd",
        // Russian
        "это сообщение удалено",
        // Turkish
        "bu mesaj silindi"
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        Log.i(TAG, "Notification listener connected — ready to capture WhatsApp events.")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        connected = false
        Log.w(TAG, "Notification listener disconnected. Requesting rebind.")
        try {
            val component = android.content.ComponentName(applicationContext, NotificationListener::class.java)
            requestRebind(component)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request rebind", e)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Log.v(TAG, "Notification received from: ${sbn.packageName}")
        if (sbn.packageName !in targetPackages) {
            // Log non-target packages only at verbose to avoid spamming logcat.
            Log.v(TAG, "Ignoring notification from ${sbn.packageName} (not in target list)")
            return
        }
        Log.d(TAG, "Processing WhatsApp/Test notification from: ${sbn.packageName}")
        val notification = sbn.notification ?: run {
            Log.w(TAG, "Notification object is null")
            return
        }
        val extras = notification.extras ?: run {
            Log.w(TAG, "Notification extras are null")
            return
        }

        // 1. Group summary check
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
            Log.d(TAG, "Ignoring group summary notification from ${sbn.packageName}")
            return
        }

        val appVariant = when (sbn.packageName) {
            "com.whatsapp.w4b" -> "WA_BIZ"
            "com.example.notificationexplorer" -> "TEST"
            "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging" -> "SMS"
            "com.google.android.dialer", "com.android.phone",
            "com.samsung.android.incallui", "com.oneplus.dialer",
            "com.motorola.incallui" -> "PHONE"
            "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus" -> "TG"
            else -> "WA"
        }

        // ── Early call-notification branch ────────────────────────────────────
        if (isCallNotification(notification, extras)) {
            val rawTitle = try { extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() } catch (e: Exception) { null }
            val rawText  = try { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() } catch (e: Exception) { null }
            val callerName = rawTitle?.trim()?.takeIf { it.isNotBlank() } ?: "Unknown"
            val callType   = parseCallType(notification, extras, sbn.packageName)
            val phone = try {
                extras.getStringArray(Notification.EXTRA_PEOPLE_LIST)
                    ?.firstOrNull()?.removePrefix("tel:")?.trim()?.takeIf { it.isNotBlank() }
            } catch (e: Exception) { null }
            scope.launch {
                try {
                    val db = AppDatabase.getInstance(applicationContext)
                    saveCall(
                        db          = db,
                        packageName = sbn.packageName,
                        appVariant  = appVariant,
                        callerName  = callerName,
                        callType    = callType,
                        detail      = rawText,
                        phone       = phone,
                        postTime    = sbn.postTime
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Error saving call notification", e)
                }
            }
            return
        }

        val rawTitle = try { extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() } catch (e: Exception) { null }
        val text = try { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() } catch (e: Exception) { null }
        val bigText = try { extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() } catch (e: Exception) { null }
        val summaryText = try { extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString() } catch (e: Exception) { null }
        val finalText = bigText ?: text ?: summaryText

        // 2. Content-based summary notification check (useless summaries like "WA Business: 2 messages from 2 chats")
        if (isSummaryNotification(rawTitle, finalText)) {
            Log.d(TAG, "Ignoring summary notification: Title='$rawTitle', Text='$finalText'")
            return
        }

        // 3. System / Backup notification routing
        val isSystem = isSystemNotification(rawTitle, finalText)
        var conversationTitle = if (isSystem) {
            "System Messages"
        } else {
            cleanConversationTitle(rawTitle)
        }

        // Defensive try/catch for extras parsing
        val selfName = try {
            extras.getCharSequence(NotificationCompat.EXTRA_SELF_DISPLAY_NAME)?.toString()
        } catch (e: Exception) { null }

        val senderPhone = try {
            extras.getStringArray(Notification.EXTRA_PEOPLE_LIST)
                ?.firstOrNull()?.removePrefix("tel:")?.trim()?.takeIf { it.isNotBlank() }
        } catch (e: Exception) { null }

        val messagingStyle = try {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        } catch (e: Exception) { null }
        
        val currentMessages = messagingStyle?.messages
        val historicMessages = messagingStyle?.historicMessages

        // Fallback for SMS or unknown titles (Issue 4)
        if (!isSystem && conversationTitle.isNullOrBlank()) {
            conversationTitle = rawTitle?.trim()?.takeIf { it.isNotBlank() }
            if (conversationTitle.isNullOrBlank()) {
                val allStyleMsgs = (historicMessages.orEmpty() + currentMessages.orEmpty())
                conversationTitle = allStyleMsgs.lastOrNull()?.person?.name?.toString()
            }
            if (conversationTitle.isNullOrBlank()) {
                conversationTitle = "Unknown"
            }
        }

        if (conversationTitle.isNullOrBlank()) {
            Log.w(TAG, "Conversation title is blank after fallbacks. Ignoring to prevent crash.")
            return
        }

        Log.d(TAG, "Processing notification for: $conversationTitle from $appVariant")
        val db = AppDatabase.getInstance(applicationContext)

        // Collect all extra key names for debugging (no values stored for privacy).
        val extraKeys = extras.keySet().joinToString(",")
        Log.v(TAG, "Notification extra keys: $extraKeys")

        scope.launch {
            try {
                val allStyleMessages = (historicMessages.orEmpty() + currentMessages.orEmpty())
                Log.d(TAG, "Found ${allStyleMessages.size} style messages and ${currentMessages?.size ?: 0} current ones")

                if (allStyleMessages.isNotEmpty()) {
                    for (msg in allStyleMessages) {
                        val sender = if (isSystem) "System" else (msg.person?.name?.toString() ?: conversationTitle)
                        val isMe = selfName != null && sender == selfName
                        val isStickerMsg = msg.dataMimeType == "image/webp" &&
                                msg.text.isNullOrBlank()
                        
                        // Extract reply and reaction info if available (API 24+)
                        val msgExtras = msg.extras
                        val replySender = msgExtras.getCharSequence("android.messagingUser")?.toString()
                        val replyText = msgExtras.getCharSequence("android.text")?.toString()
                        
                        // Reactions are often in the notification text itself when it's just a reaction update
                        // or in subText/summaryText.
                        var reactions = msgExtras.getCharSequence("android.subText")?.toString()
                            ?.takeIf { it.any { char -> char.isSurrogate() } }
                        
                        // Fallback: Check if the text itself is just an emoji reaction (common for some versions)
                        if (reactions == null && msg.text?.length ?: 0 <= 5) {
                            val textStr = msg.text?.toString() ?: ""
                            if (textStr.any { it.isSurrogate() }) {
                                reactions = textStr
                            }
                        }

                        Log.d(TAG, "Saving style message from $sender: ${msg.text?.take(20)}...")
                        saveMessage(
                            db = db,
                            packageName = sbn.packageName,
                            appVariant = appVariant,
                            conversationTitle = conversationTitle,
                            sender = sender,
                            senderPhone = senderPhone,
                            text = msg.text?.toString(),
                            timestamp = msg.timestamp,
                            postTime = sbn.postTime,
                            notificationKey = sbn.key,
                            dataUri = msg.dataUri,
                            dataMimeType = msg.dataMimeType,
                            isFromMe = isMe,
                            isSticker = isStickerMsg,
                            rawExtraKeys = extraKeys,
                            replyToSender = replySender,
                            replyToText = replyText,
                            reactions = reactions
                        )
                    }
                } else {
                    // MessagingStyle extraction failed or is empty. Try fallback to standard extras.
                    // This is crucial for older WhatsApp versions or specific notification summaries.
                    if (finalText != null) {
                        val picture = extras.get(Notification.EXTRA_PICTURE) as? Bitmap
                        Log.d(TAG, "Saving fallback message: ${finalText.take(20)}...")
                        val sender = if (isSystem) "System" else conversationTitle
                        saveMessage(
                            db = db,
                            packageName = sbn.packageName,
                            appVariant = appVariant,
                            conversationTitle = conversationTitle,
                            sender = sender,
                            senderPhone = senderPhone,
                            text = finalText,
                            timestamp = sbn.postTime,
                            postTime = sbn.postTime,
                            notificationKey = sbn.key,
                            dataUri = null,
                            dataMimeType = null,
                            fallbackBitmap = picture,
                            rawExtraKeys = extraKeys
                        )
                    } else {
                        Log.w(TAG, "Could not extract any text from notification $extraKeys")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save WhatsApp notification", e)
            }
        }
    }

    @Suppress("LongParameterList")
    private suspend fun saveMessage(
        db: AppDatabase,
        packageName: String,
        appVariant: String,
        conversationTitle: String?,
        sender: String?,
        senderPhone: String?,
        text: String?,
        timestamp: Long,
        postTime: Long,
        notificationKey: String?,
        dataUri: Uri?,
        dataMimeType: String?,
        fallbackBitmap: Bitmap? = null,
        isFromMe: Boolean = false,
        isSticker: Boolean = false,
        rawExtraKeys: String? = null,
        replyToSender: String? = null,
        replyToText: String? = null,
        reactions: String? = null
    ) {
        val dedupeKey = "${conversationTitle ?: ""}|${sender ?: ""}|${text ?: ""}|$timestamp"
        if (db.messageDao().exists(dedupeKey)) {
            Log.v(TAG, "Message already exists (dedupe hit): $dedupeKey")
            // Already captured from a previous bundle re-post; skip silently.
            return
        }

        // Time-window duplicate check (within 10 seconds)
        val minTime = timestamp - 10000L
        val maxTime = timestamp + 10000L
        if (db.messageDao().existsSimilar(conversationTitle, sender, text, minTime, maxTime)) {
            Log.v(TAG, "Message already exists within 10s window: $conversationTitle | $sender | $text")
            return
        }

        // System messages in-place update to prevent repetitive progress notifications
        if (conversationTitle == "System Messages") {
            val lastSystemMsg = db.messageDao().getLastSystemMessage()
            if (lastSystemMsg != null) {
                // Strip percentage progress indicators to match consecutive updates of same progress
                val cleanCurrent = text?.replace(Regex("""\(\d+%\)"""), "")?.replace(Regex("""\d+%"""), "")?.trim().orEmpty()
                val cleanLast = lastSystemMsg.messageText?.replace(Regex("""\(\d+%\)"""), "")?.replace(Regex("""\d+%"""), "")?.trim().orEmpty()
                
                if (cleanCurrent == cleanLast) {
                    db.messageDao().updateMessage(
                        id = lastSystemMsg.id,
                        text = text,
                        timestamp = timestamp,
                        postTime = postTime,
                        dedupeKey = dedupeKey
                    )
                    Log.i(TAG, "Updated last system message in-place: $dedupeKey")
                    return
                }
            }
        }

        Log.i(TAG, "Inserting new message into DB: $dedupeKey")

        var messageType = "TEXT"
        var mediaPath: String? = null

        when {
            dataUri != null -> {
                val (type, path) = extractMedia(dataUri, dataMimeType, notificationKey ?: "n")
                messageType = if (isSticker) "STICKER" else type
                mediaPath = path
            }
            fallbackBitmap != null -> {
                mediaPath = saveBitmap(fallbackBitmap, notificationKey ?: "n")
                messageType = "IMAGE"
            }
            isSticker -> messageType = "STICKER"
        }

        try {
            db.messageDao().insert(
                MessageEntity(
                    packageName = packageName,
                    appVariant = appVariant,
                    conversationTitle = conversationTitle,
                    sender = sender,
                    senderPhone = senderPhone,
                    messageText = text,
                    messageType = messageType,
                    mediaPath = mediaPath,
                    timestamp = timestamp,
                    notificationKey = notificationKey,
                    postTime = postTime,
                    dedupeKey = dedupeKey,
                    isFromMe = isFromMe,
                    isSticker = isSticker || messageType == "STICKER",
                    rawNotificationExtras = rawExtraKeys,
                    replyToSender = replyToSender,
                    replyToText = replyToText,
                    reactions = reactions
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Database insertion failed for $dedupeKey", e)
        }

        // Check if this notification is a deletion event and tag the original.
        val isDeletionNotice = !text.isNullOrBlank() &&
            deletionPhrases.any { text.trim().lowercase().contains(it) }
        if (isDeletionNotice) {
            db.messageDao().markPreviousAsDeleted(conversationTitle, sender, postTime)
        }
    }

    /** Copies media from a content/file URI into our private files directory. */
    private fun extractMedia(uri: Uri, mimeType: String?, keySeed: String): Pair<String, String?> {
        val mime = mimeType ?: ""
        return try {
            val input = contentResolver.openInputStream(uri) ?: return "TEXT" to null
            val ext = when {
                mime.startsWith("image/webp") -> "webp"
                mime.startsWith("image") -> "jpg"
                mime.startsWith("video") -> "mp4"
                mime.startsWith("audio") -> "ogg"
                else -> "bin"
            }
            val dir = File(filesDir, "wa_media").apply { mkdirs() }
            val outFile = File(dir, "${keySeed.hashCode()}_${System.currentTimeMillis()}.$ext")
            input.use { inStream -> FileOutputStream(outFile).use { out -> inStream.copyTo(out) } }
            val type = when {
                mime.startsWith("image/webp") -> "STICKER"
                mime.startsWith("image") -> "IMAGE"
                mime.startsWith("video") -> "VIDEO"
                mime.startsWith("audio") -> "AUDIO"
                else -> "DOCUMENT"
            }
            type to outFile.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Could not copy attached media from URI", e)
            "TEXT" to null
        }
    }

    private fun saveBitmap(bitmap: Bitmap, keySeed: String): String? {
        return try {
            val dir = File(filesDir, "wa_media").apply { mkdirs() }
            val outFile = File(dir, "${keySeed.hashCode()}_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            outFile.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Could not save fallback bitmap", e)
            null
        }
    }

    private fun cleanConversationTitle(title: String?): String? {
        if (title == null) return null
        // Matches patterns like "Group Name (5 messages): Shima" or "Group Name (2 messages)"
        val pattern = Regex("""\s*\([0-9\u0660-\u0669\u06F0-\u06F9]+\s*[^)]*\)(?::\s*.*)?$""")
        return title.replace(pattern, "").trim()
    }

    // ── Call notification helpers ─────────────────────────────────────────────

    /**
     * Returns true when this notification represents a phone/video call event.
     * Checks (in priority order):
     *  1. Android notification category == CATEGORY_CALL
     *  2. Notification channel ID contains "call"
     *  3. Title/text contains known call keywords
     */
    private fun isCallNotification(notification: Notification, extras: Bundle): Boolean {
        if (notification.category == Notification.CATEGORY_CALL) return true
        val channelId = notification.channelId?.lowercase() ?: ""
        if (channelId.contains("call")) return true
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase() ?: ""
        val text  = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.lowercase()  ?: ""
        val callKeywords = listOf(
            "incoming call", "outgoing call", "missed call", "ongoing call",
            "voice call", "video call", "calling", "ringing",
            // Farsi / Arabic
            "تماس از دست رفته", "تماس ورودی", "در حال مکالمه",
            // Portuguese
            "chamada perdida", "chamada recebida", "chamada de voz",
            // Spanish
            "llamada perdida", "llamada entrante"
        )
        return callKeywords.any { title.contains(it) || text.contains(it) }
    }

    /**
     * Determines call type from notification metadata.
     * Returns one of: CALL_MISSED, CALL_INCOMING, CALL_OUTGOING,
     *                 CALL_VIDEO_MISSED, CALL_VIDEO_INCOMING, CALL_VIDEO_OUTGOING, CALL_ONGOING
     */
    private fun parseCallType(notification: Notification, extras: Bundle, pkg: String): String {
        val channelId = notification.channelId?.lowercase() ?: ""
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase() ?: ""
        val text  = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.lowercase()  ?: ""
        val combined = "$channelId $title $text"
        val isVideo = combined.contains("video")
        return when {
            combined.contains("missed") || combined.contains("از دست رفته") ||
                combined.contains("perdida") ->
                if (isVideo) "CALL_VIDEO_MISSED" else "CALL_MISSED"
            combined.contains("outgoing") || combined.contains("خروجی") ->
                if (isVideo) "CALL_VIDEO_OUTGOING" else "CALL_OUTGOING"
            combined.contains("ongoing") || combined.contains("in progress") ||
                combined.contains("در حال") ->
                "CALL_ONGOING"
            combined.contains("incoming") || combined.contains("ringing") ||
                combined.contains("calling") || combined.contains("ورودی") ->
                if (isVideo) "CALL_VIDEO_INCOMING" else "CALL_INCOMING"
            else -> if (isVideo) "CALL_VIDEO_INCOMING" else "CALL_INCOMING"
        }
    }

    /** Persists a call event into the messages table. */
    private suspend fun saveCall(
        db: AppDatabase,
        packageName: String,
        appVariant: String,
        callerName: String,
        callType: String,
        detail: String?,
        phone: String?,
        postTime: Long
    ) {
        val dedupeKey = "CALL|$packageName|$callerName|$callType|${postTime / 10_000}"
        if (db.messageDao().exists(dedupeKey)) {
            Log.d(TAG, "Duplicate call notification skipped: $dedupeKey")
            return
        }
        val entity = MessageEntity(
            packageName          = packageName,
            conversationTitle    = callerName,
            sender               = callerName,
            messageText          = detail,
            messageType          = callType,
            mediaPath            = null,
            timestamp            = postTime,
            notificationKey      = null,
            postTime             = postTime,
            dedupeKey            = dedupeKey,
            senderPhone          = phone,
            appVariant           = appVariant
        )
        db.messageDao().insert(entity)
        Log.i(TAG, "Saved call: $callType from $callerName ($packageName)")
    }

    private fun isSummaryNotification(title: String?, text: String?): Boolean {
        if (title == null || text == null) return false
        val cleanTitle = title.trim().lowercase()
        val cleanText = text.trim().lowercase()
        val isWaTitle = cleanTitle == "whatsapp" || cleanTitle == "wa business" || cleanTitle == "whatsapp business"
        
        if (isWaTitle) {
            val summaryRegex = Regex("""\d+\s+(messages?|chats?|conversas?|mensagens?|mensajes?|nachrichten?|discussions?|conversations?)""")
            if (summaryRegex.containsMatchIn(cleanText) || cleanText.contains("messages from") || cleanText.contains("conversas de")) {
                return true
            }
        }
        return false
    }

    private fun isSystemNotification(title: String?, text: String?): Boolean {
        if (title == null) return false
        val cleanTitle = title.trim().lowercase()
        val cleanText = text?.trim()?.lowercase().orEmpty()

        val systemKeywords = listOf(
            "backup", "back up", "backing up", "restoring", "restore", "transferring",
            "sending media", "preparing backup", "finished backup", "looking for backup",
            "checking for new messages", "whatsapp web", "whatsapp is running",
            "running in the background", "background active"
        )
        
        val isSystemPhrase = cleanTitle.contains("backup") || 
                cleanTitle.contains("backing up") || 
                cleanTitle.contains("finished backup") ||
                cleanTitle.contains("backup in progress") ||
                cleanTitle.contains("checking for new messages")
                
        val hasKeyword = systemKeywords.any { cleanTitle.contains(it) || cleanText.contains(it) }
        
        return isSystemPhrase || hasKeyword
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        // Content is already persisted in onNotificationPosted.
        // We deliberately never call cancelNotification() / snoozeNotification()
        // or open the conversation, so WhatsApp read receipts are never triggered.
    }
}
