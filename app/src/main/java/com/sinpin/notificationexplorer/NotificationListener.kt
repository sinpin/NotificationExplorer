package com.sinpin.notificationexplorer

import android.app.Notification
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.sinpin.notificationexplorer.db.AppDatabase
import com.sinpin.notificationexplorer.db.MessageEntity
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
    private val deviceId: String by lazy {
        Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
    }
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
        "org.thunderdog.challegram",
        "com.sinpin.notificationexplorer",
        "com.google.android.gm",
        "com.microsoft.teams",
        "com.microsoft.office.outlook",
        // Facebook Messenger
        "com.facebook.orca",
        "com.facebook.mlite",
        // VoIP / Messaging Apps
        "com.fongo.dellvoice",
        "com.pinger.textfree",
        "com.pinger.textfree.call",
        // HouseSigma – property listing app
        "com.housesigma.android",
        // Finance/Banking
        "com.rbc.mobile.android",
        "com.td.mbna",
        "com.cibc.android.mobi",
        "com.scotiabank.banking",
        "com.bmo.mobile",
        "com.interac.android.etransfer",
        "com.google.android.apps.walletnfcrel",
        "com.google.android.gms",
        "com.paypal.android.p2pmobile"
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

    private val reactionPatterns = listOf(
        Regex(".* reacted (.*) to \".*\""),
        Regex("(.*) to \".*\""), // Some versions just show Emoji to "Message"
        Regex("Reacted (.*) to: .*"),
        Regex("(.*) to your message") // Teams style
    )

    private fun isReaction(text: String?): String? {
        if (text == null) return null
        for (pattern in reactionPatterns) {
            val match = pattern.find(text)
            if (match != null) {
                val emoji = match.groupValues[1].trim()
                // Ensure it's likely an emoji (contains non-ASCII or specific length)
                if (emoji.length <= 8 && emoji.any { it.code > 127 }) return emoji
            }
        }
        return null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Log.v(TAG, "Notification received from: ${sbn.packageName}")
        if (!com.sinpin.notificationexplorer.settings.SettingsManager.isNotificationCaptureEnabled(applicationContext)) {
            Log.d(TAG, "Notification capture disabled in settings; skipping.")
            return
        }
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
            "com.sinpin.notificationexplorer" -> "TEST"
            "com.google.android.apps.messaging", "com.android.messaging", "com.samsung.android.messaging" -> "SMS"
            "com.google.android.dialer", "com.android.phone",
            "com.samsung.android.incallui", "com.oneplus.dialer",
            "com.motorola.incallui" -> "PHONE"
            "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram" -> "TG"
            "com.google.android.gm" -> "GMAIL"
            "com.microsoft.teams" -> "TEAMS"
            "com.microsoft.office.outlook" -> "OUTLOOK"
            "com.facebook.orca", "com.facebook.mlite" -> "FB"
            "com.fongo.dellvoice" -> "FONGO"
            "com.pinger.textfree", "com.pinger.textfree.call" -> "TEXTFREE"
            "com.housesigma.android" -> "HOUSESIGMA"
            "com.rbc.mobile.android", "com.td.mbna", "com.cibc.android.mobi",
            "com.scotiabank.banking", "com.bmo.mobile", "com.interac.android.etransfer",
            "com.google.android.apps.walletnfcrel", "com.google.android.gms",
            "com.paypal.android.p2pmobile" -> "FINANCE"
            else -> "WA"
        }

        // Filter Google Play Services for Finance only
        if (sbn.packageName == "com.google.android.gms") {
            val titleStr = try { extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase() } catch (e: Exception) { "" } ?: ""
            val textStr = try { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.lowercase() } catch (e: Exception) { "" } ?: ""
            val combined = "$titleStr $textStr"
            val financeKeywords = listOf("wallet", "pay", "payment", "card", "spent", "purchase", "transaction", "charged")
            if (financeKeywords.none { combined.contains(it) }) {
                Log.d(TAG, "Ignoring non-finance Google Play Services notification")
                return
            }
        }

        // Ignore Telegram music playback notifications:
        // 1. By category (Transport/Service/Status)
        // 2. By title that looks like a media filename (e.g., "05_julio_iglesias.mp3")
        if (appVariant == "TG") {
            val isMusicCategory = notification.category == Notification.CATEGORY_TRANSPORT
                    || notification.category == Notification.CATEGORY_SERVICE
                    || notification.category == Notification.CATEGORY_STATUS
            val rawTitleForCheck = try { extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() } catch (_: Exception) { null }
            val isMusicFilename = rawTitleForCheck?.let { t ->
                val lower = t.lowercase().trimEnd()
                lower.endsWith(".mp3") || lower.endsWith(".mp4") || lower.endsWith(".m4a") ||
                lower.endsWith(".ogg") || lower.endsWith(".opus") || lower.endsWith(".flac") ||
                lower.endsWith(".wav") || lower.endsWith(".aac") || lower.endsWith(".wma") ||
                lower.endsWith(".webm") || lower.endsWith(".mkv") || lower.endsWith(".avi")
            } ?: false
            if (isMusicCategory || isMusicFilename) {
                Log.d(TAG, "Ignoring Telegram music playback notification: title=$rawTitleForCheck category=${notification.category}")
                return
            }
        }

        // ── Facebook: skip non-message notifications (likes, reactions, comments) ──
        if (appVariant == "FB") {
            val fbTitle = try { extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() } catch (e: Exception) { null } ?: ""
            val fbText  = try { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()  } catch (e: Exception) { null } ?: ""
            val combined = "$fbTitle $fbText".lowercase()
            // Only skip pure social/non-message notifications that have no messaging style
            val fbStyle = try { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification) } catch (e: Exception) { null }
            // If MessagingStyle is present, it's a direct message — always process it
            if (fbStyle == null) {
                val nonMsgKeywords = listOf(
                    "tagged you", "mentioned you in", "shared your",
                    "birthday", "marketplace", "memory", "suggested",
                    "friend request", "event reminder", "پسندید", "واکنش نشان داد"
                )
                if (nonMsgKeywords.any { combined.contains(it) }) {
                    Log.d(TAG, "Ignoring Facebook non-message notification: $fbTitle")
                    return
                }
                // Also skip if there's zero text content
                if (fbText.isBlank() && fbTitle.isBlank()) {
                    Log.d(TAG, "Ignoring Facebook notification with no message content")
                    return
                }
            }
        }

        // ── HouseSigma: group by extracted property address ───────────────────
        if (appVariant == "HOUSESIGMA") {
            val hsTitle = try { extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() } catch (e: Exception) { null } ?: ""
            val hsText  = try { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()  } catch (e: Exception) { null } ?: ""

            // Extract address: HouseSigma usually formats notifications as:
            //   "Sold: 123 Main St, Toronto" or "123 Main St, Toronto – Price Changed"
            val address = extractHouseSigmaAddress(hsTitle, hsText)
            val status  = extractHouseSigmaStatus(hsTitle, hsText)
            val body    = if (status.isNotBlank()) "[$status] $hsText" else hsText

            scope.launch {
                try {
                    val db = AppDatabase.getInstance(applicationContext)
                    val dedupeKey = "$deviceId|HS_${address}_${sbn.postTime}"
                    if (!db.messageDao().exists(dedupeKey)) {
                        db.messageDao().insert(
                            MessageEntity(
                                packageName       = sbn.packageName,
                                conversationTitle = address,
                                sender            = status.ifBlank { "HouseSigma" },
                                messageText       = body,
                                messageType       = "TEXT",
                                mediaPath         = null,
                                timestamp         = sbn.postTime,
                                notificationKey   = sbn.key,
                                postTime          = sbn.postTime,
                                dedupeKey         = dedupeKey,
                                isReadMessage     = false,
                                deviceId          = deviceId
                            )
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error saving HouseSigma notification", e)
                }
            }
            return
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

        val rawTitle = try { extras.getCharSequence(Notification.EXTRA_TITLE) } catch (e: Exception) { null }
        val text = try { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() } catch (e: Exception) { null }
        val bigText = try { extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() } catch (e: Exception) { null }
        val summaryText = try { extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString() } catch (e: Exception) { null }
        val finalText = bigText ?: text ?: summaryText

        // 2. Content-based summary notification check (useless summaries like "WA Business: 2 messages from 2 chats")
        if (isSummaryNotification(rawTitle?.toString(), finalText)) {
            Log.d(TAG, "Ignoring summary notification: Title='$rawTitle', Text='$finalText'")
            return
        }

        // 3. System / Backup notification routing
        val isSystem = isSystemNotification(rawTitle?.toString(), finalText)
        
        val originalTitle = rawTitle?.toString() ?: ""
        var conversationTitle = if (isSystem) {
            "System Messages"
        } else if (appVariant == "GMAIL") {
            val lines = finalText?.split('\n')
            if (!lines.isNullOrEmpty() && lines[0].isNotBlank()) lines[0].trim() else originalTitle.ifBlank { "Gmail" }
        } else if (appVariant == "OUTLOOK") {
            val lines = finalText?.split('\n')
            if (!lines.isNullOrEmpty() && lines[0].isNotBlank()) lines[0].trim() else originalTitle.ifBlank { "Outlook" }
        } else if (appVariant == "FINANCE") {
            if (originalTitle.isNotBlank()) originalTitle else if (finalText != null && finalText.contains(",")) finalText.substringBefore(",").trim() else "Finance"
        } else if (appVariant == "TEAMS") {
            val (t, _) = ChatUtils.parseTeamsTitle(originalTitle)
            t ?: "Teams"
        } else {
            ChatUtils.cleanConversationTitle(originalTitle)
        }

        if (originalTitle != conversationTitle && !isSystem && appVariant != "GMAIL" && appVariant != "TEAMS" && appVariant != "OUTLOOK" && conversationTitle != null) {
            Log.d(TAG, "Cleaned title: '${ChatUtils.escapeString(originalTitle)}' -> '$conversationTitle'")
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
            val fallbackTitle = rawTitle?.toString()?.trim()?.takeIf { it.isNotBlank() }
            conversationTitle = ChatUtils.cleanConversationTitle(fallbackTitle)
            if (conversationTitle.isNullOrBlank()) {
                val allStyleMsgs = (historicMessages.orEmpty() + currentMessages.orEmpty())
                val personName = allStyleMsgs.lastOrNull()?.person?.name?.toString()
                conversationTitle = ChatUtils.cleanConversationTitle(personName)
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
                if (appVariant == "WA" || appVariant == "WA_BIZ") {
                    val picture = extras.get(Notification.EXTRA_PICTURE)
                    val txt = text?.lowercase() ?: ""
                    if (picture == null && (txt.contains("📷") || txt.contains("photo") || txt.contains("image") || txt.contains("عکس") || txt.contains("تصویر"))) {
                        kotlinx.coroutines.delay(1500)
                    }
                }

                val allStyleMessages = (historicMessages.orEmpty() + currentMessages.orEmpty())
                Log.d(TAG, "Found ${allStyleMessages.size} style messages and ${currentMessages?.size ?: 0} current ones")

                if (allStyleMessages.isNotEmpty()) {
                    for (msg in allStyleMessages) {
                        var msgTextStr = msg.text?.toString()
                        
                        // Telegram fallback: if text is just "Message" or "Photo" or similar, try pulling real text
                        if (appVariant == "TG" && (msgTextStr == "Message" || msgTextStr.isNullOrBlank())) {
                            val altText = finalText?.trim()
                            if (!altText.isNullOrBlank()) msgTextStr = altText
                        }

                        var finalConversationTitle = conversationTitle
                        val sender = if (isSystem) {
                            "System"
                        } else if (appVariant == "GMAIL" || appVariant == "OUTLOOK") {
                            rawTitle?.toString()
                        } else if (appVariant == "TEAMS") {
                            val teamsRaw = msg.person?.name?.toString() ?: rawTitle?.toString()
                            val parsed = ChatUtils.parseTeamsTitle(teamsRaw)
                            if (parsed.first != null && parsed.first != "Teams") {
                                finalConversationTitle = parsed.first
                            }
                            parsed.second ?: teamsRaw
                        } else if (appVariant == "SMS" || appVariant == "PHONE") {
                            // Resolve phone number to contact name for deduplication
                            val rawSender = msg.person?.name?.toString() ?: conversationTitle ?: ""
                            val resolved = ContactUtils.resolveContactName(applicationContext, rawSender)
                            finalConversationTitle = resolved
                            resolved
                        } else {
                            msg.person?.name?.toString() ?: conversationTitle
                        }
                        val isMe = selfName != null && sender == selfName
                        val isStickerMsg = msg.dataMimeType == "image/webp" &&
                                msgTextStr.isNullOrBlank()
                        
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

                        Log.d(TAG, "Saving style message from $sender: ${msgTextStr?.take(20)}...")
                        saveMessage(
                            db = db,
                            packageName = sbn.packageName,
                            appVariant = appVariant,
                            conversationTitle = finalConversationTitle,
                            sender = sender,
                            senderPhone = senderPhone,
                            text = msgTextStr,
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
                            reactions = reactions,
                            deviceId = deviceId
                        )
                    }
                } else {
                    // MessagingStyle extraction failed or is empty. Try fallback to standard extras.
                    // This is crucial for older WhatsApp versions or specific notification summaries.
                    if (finalText != null) {
                        val picture = extras.get(Notification.EXTRA_PICTURE) as? Bitmap
                        Log.d(TAG, "Saving fallback message: ${finalText.take(20)}...")
                        var finalConversationTitle = conversationTitle
                        val sender = if (isSystem) {
                            "System"
                        } else if (appVariant == "GMAIL") {
                            rawTitle?.toString()
                        } else if (appVariant == "TEAMS") {
                            val parsed = ChatUtils.parseTeamsTitle(rawTitle?.toString())
                            if (parsed.first != null && parsed.first != "Teams") {
                                finalConversationTitle = parsed.first
                            }
                            parsed.second ?: rawTitle?.toString()
                        } else if (appVariant == "SMS" || appVariant == "PHONE") {
                            val rawName = rawTitle?.toString() ?: conversationTitle ?: ""
                            val resolved = ContactUtils.resolveContactName(applicationContext, rawName)
                            finalConversationTitle = resolved
                            resolved
                        } else {
                            conversationTitle
                        }
                        saveMessage(
                            db = db,
                            packageName = sbn.packageName,
                            appVariant = appVariant,
                            conversationTitle = finalConversationTitle,
                            sender = sender,
                            senderPhone = senderPhone,
                            text = finalText,
                            timestamp = sbn.postTime,
                            postTime = sbn.postTime,
                            notificationKey = sbn.key,
                            dataUri = null,
                            dataMimeType = null,
                            fallbackBitmap = picture,
                            rawExtraKeys = extraKeys,
                            deviceId = deviceId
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
        reactions: String? = null,
        deviceId: String? = null
    ) {
        val dedupeKey = "${deviceId ?: ""}|${conversationTitle ?: ""}|${sender ?: ""}|${text ?: ""}|$timestamp"
        if (db.messageDao().exists(dedupeKey)) {
            Log.v(TAG, "Message already exists (dedupe hit): $dedupeKey")
            // Already captured — but if the new one has complete media and the stored one
            // has no mediaPath (was saved from a partial/preview URI), update it.
            val existing = db.messageDao().getByDedupeKey(dedupeKey)
            if (existing != null && existing.mediaPath.isNullOrBlank()) {
                try {
                    when {
                        dataUri != null -> {
                            val (_, path) = extractMedia(dataUri, dataMimeType, notificationKey ?: "n")
                            if (!path.isNullOrBlank()) {
                                db.messageDao().updateMediaPath(existing.id, path)
                                Log.i(TAG, "Updated mediaPath (dedupe) via dataUri: $path")
                            }
                        }
                        fallbackBitmap != null -> {
                            // WhatsApp sends a text-only "📷 Photo" notification first, then
                            // a second notification with the actual EXTRA_PICTURE bitmap.
                            val path = saveBitmap(fallbackBitmap, notificationKey ?: "n")
                            if (!path.isNullOrBlank()) {
                                db.messageDao().updateMediaPath(existing.id, path)
                                Log.i(TAG, "Upgraded WhatsApp photo (dedupe) via fallbackBitmap: $path")
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not update media for existing message", e)
                }
            }
            return
        }

        // Time-window duplicate check (within 10 seconds, same title+sender+text)
        val minTime = timestamp - 10000L
        val maxTime = timestamp + 10000L
        val similarId = db.messageDao().findSimilarId(conversationTitle, sender, text, minTime, maxTime)
        if (similarId != null) {
            Log.v(TAG, "Message already exists within 10s window: $conversationTitle | $sender | $text")
            // For media messages: if the existing row has no mediaPath but we now have
            // a completed dataUri/bitmap, upgrade the stored record instead of discarding.
            val existingRecord = db.messageDao().getById(similarId)
            if (existingRecord != null && existingRecord.mediaPath.isNullOrBlank()) {
                try {
                    when {
                        dataUri != null -> {
                            val (_, path) = extractMedia(dataUri, dataMimeType, notificationKey ?: "n")
                            if (!path.isNullOrBlank()) {
                                db.messageDao().updateMediaPath(existingRecord.id, path)
                                Log.i(TAG, "Upgraded media (10s window) via dataUri: $path")
                            }
                        }
                        fallbackBitmap != null -> {
                            // WhatsApp photo upgrade: second notification has the bitmap.
                            val path = saveBitmap(fallbackBitmap, notificationKey ?: "n")
                            if (!path.isNullOrBlank()) {
                                db.messageDao().updateMediaPath(existingRecord.id, path)
                                Log.i(TAG, "Upgraded WhatsApp photo (10s window) via fallbackBitmap: $path")
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not upgrade media for window duplicate", e)
                }
            }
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

        // ── Detect Mentions ───────────────────────────────────────────────────
        val textStr = text ?: ""
        val isMention = textStr.lowercase().contains("mentioned you")
        
        if (isMention && !messageType.contains("_IMPORTANT")) {
            messageType += "_IMPORTANT"
        }

        val importantKeywords = com.sinpin.notificationexplorer.settings.SettingsManager
            .getImportantKeywords(applicationContext)
        val isDirectMatch = importantKeywords.any { keyword ->
            val trimmedKeyword = keyword.trim()
            if (trimmedKeyword.isBlank()) false
            else textStr.contains(trimmedKeyword) || (sender?.contains(trimmedKeyword) == true)
        }
        if (isDirectMatch && !messageType.contains("_IMPORTANT")) {
            messageType += "_IMPORTANT"
        }

        try {
            val app = application as? NotificationExplorerApp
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
                    reactions = reactions,
                    deviceId = deviceId
                )
            ).let { rowId ->
                // Upload to Firebase if it's a new message
                if (rowId > 0) {
                    val entity = db.messageDao().getById(rowId)
                    if (entity != null) {
                        app?.firebaseSyncManager?.uploadMessage(entity)
                    }
                }
            }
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
        val titleAndText = "$title $text"
        val isVideo = combined.contains("video")
        
        // Prioritize missed and outgoing which are definitive states
        return when {
            combined.contains("missed") || combined.contains("از دست رفته") ||
                combined.contains("perdida") ->
                if (isVideo) "CALL_VIDEO_MISSED" else "CALL_MISSED"
                
            combined.contains("outgoing") || combined.contains("خروجی") ->
                if (isVideo) "CALL_VIDEO_OUTGOING" else "CALL_OUTGOING"
                
            // Check incoming before ongoing because channelId might contain "ongoing_call"
            titleAndText.contains("incoming") || titleAndText.contains("ringing") ||
                titleAndText.contains("calling") || titleAndText.contains("ورودی") ||
                combined.contains("incoming_call") ->
                if (isVideo) "CALL_VIDEO_INCOMING" else "CALL_INCOMING"
                
            titleAndText.contains("ongoing") || titleAndText.contains("in progress") ||
                titleAndText.contains("در حال") ->
                "CALL_ONGOING"
                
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
        // Window: 15 min for ongoing, 5 min for all others
        val windowMs = if (callType == "CALL_ONGOING") 15 * 60 * 1000L else 5 * 60 * 1000L
        val windowStart = postTime - windowMs
        val existing = db.messageDao().findLatestCallForCaller(callerName, packageName, windowStart)

        if (existing != null) {
            // Update in-place: keep the most informative text, advance timestamp
            val bestText = when {
                !detail.isNullOrBlank() -> detail
                !existing.messageText.isNullOrBlank() -> existing.messageText
                else -> null
            }
            // Promote call type: ONGOING < INCOMING < MISSED/OUTGOING (more specific wins)
            val betterType = if (
                callType != "CALL_ONGOING" &&
                (existing.messageType == "CALL_ONGOING" || existing.messageType == "CALL_INCOMING")
            ) callType else existing.messageType

            val newDedupeKey = "$deviceId|CALL|$packageName|$callerName|$betterType|${postTime / 300_000}"
            db.messageDao().updateMessage(
                id        = existing.id,
                text      = bestText,
                timestamp = postTime,
                postTime  = postTime,
                dedupeKey = newDedupeKey
            )
            // Also fix the messageType if it should be promoted
            if (betterType != existing.messageType) {
                db.messageDao().updateCallType(existing.id, betterType)
            }
            Log.d(TAG, "Updated call in-place [$betterType] for $callerName")
            return
        }

        val dedupeKey = "$deviceId|CALL|$packageName|$callerName|$callType|${postTime / 300_000}"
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
            appVariant           = appVariant,
            deviceId             = deviceId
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

    // ── HouseSigma Helpers ────────────────────────────────────────────────────

    /**
     * Known HouseSigma notification status prefixes / keywords.
     */
    private val houseSigmaStatuses = listOf(
        "sold", "terminated", "cancelled", "canceled", "expired",
        "price change", "price changed", "price reduced", "price drop",
        "new listing", "back on market", "conditional", "firm", "leased",
        "rented", "withdrawn", "suspended", "extended", "active"
    )

    /**
     * Extracts the property address from a HouseSigma notification.
     *
     * HouseSigma notifications come in forms like:
     *   Title: "Sold: 123 Main St, Toronto, ON"       → address = "123 Main St, Toronto, ON"
     *   Title: "123 Main St, Toronto"                 → address = "123 Main St, Toronto"
     *   Text:  "Price Drop on 456 Oak Ave, Mississauga" → address = "456 Oak Ave, Mississauga"
     */
    private fun extractHouseSigmaAddress(title: String, text: String): String {
        val combined = "$title $text"

        // Pattern 1: "Status: <address>" — status keyword followed by a colon
        val colonPattern = Regex("""(?:${houseSigmaStatuses.joinToString("|") { Regex.escape(it) }})\s*:\s*(.+)""", RegexOption.IGNORE_CASE)
        colonPattern.find(combined)?.groupValues?.getOrNull(1)?.trim()?.let {
            return it.substringBefore("–").substringBefore("-").substringBefore("|").trim().ifBlank { it }
        }

        // Pattern 2: Address looks like it starts with a house number (digit + street)
        // e.g., "123 Main St" or "45 Oak Ave Unit 3"
        val addressPattern = Regex("""\b\d+\s+[A-Za-z].{5,60}(?:St|Street|Ave|Avenue|Rd|Road|Blvd|Boulevard|Dr|Drive|Crt|Court|Cres|Crescent|Way|Lane|Pl|Place|Terrace|Trail|Pkwy|Hwy)\b[^.]*""", RegexOption.IGNORE_CASE)
        addressPattern.find(combined)?.value?.trim()?.let { return it.substringBefore(". ").trim().take(100) }

        // Fallback: return the title as-is (or "Unknown Property")
        return title.substringBefore(". ").ifBlank { "Unknown Property" }
    }

    /**
     * Extracts the listing status from a HouseSigma notification title/text.
     * Returns a capitalised status string, e.g., "Sold", "Price Changed".
     */
    private fun extractHouseSigmaStatus(title: String, text: String): String {
        val combined = "$title $text".lowercase()
        return houseSigmaStatuses.firstOrNull { combined.contains(it) }
            ?.split(" ")?.joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
            ?: ""
    }
}
