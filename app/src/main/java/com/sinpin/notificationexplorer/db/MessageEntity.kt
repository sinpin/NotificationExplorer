package com.sinpin.notificationexplorer.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A single captured event — either a live WhatsApp/WA-Business notification
 * or a message imported from a WhatsApp "Export chat" file.
 *
 * New columns (version 2) all have default values so that the Room migration
 * (via fallbackToDestructiveMigration) can drop-and-recreate the table safely
 * during development, and any future migration can add the columns with ALTER.
 */
@Entity(
    tableName = "messages",
    indices = [Index(value = ["dedupeKey"], unique = true)]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,

    /** com.whatsapp  or  com.whatsapp.w4b */
    val packageName: String,

    /** WhatsApp shows the chat/group name as the notification title. */
    val conversationTitle: String?,

    /** Sender display name extracted from MessagingStyle or notification title. */
    val sender: String?,

    /** Raw text of the message. Null for pure-media messages. */
    val messageText: String?,

    /** TEXT | IMAGE | VIDEO | AUDIO | DOCUMENT | STICKER */
    val messageType: String,

    /** Absolute path inside our private files dir where media was copied. */
    val mediaPath: String?,

    /** Milliseconds timestamp from the notification or the export file. */
    val timestamp: Long,

    /** Stable key of the StatusBarNotification, null for imported messages. */
    val notificationKey: String?,

    /** System.currentTimeMillis() when the notification was posted or imported. */
    val postTime: Long,

    /**
     * Unique deduplication key so that when WhatsApp re-posts the whole
     * conversation bundle on every new message, we silently skip duplicates.
     */
    val dedupeKey: String,

    /**
     * Set to true on the original message once a subsequent
     * "This message was deleted" notification is detected for the same
     * chat + sender.
     */
    val deletionDetected: Boolean = false,

    /**
     * True only for messages identified as sent BY THE DEVICE OWNER.
     * Live notifications are always received messages (WhatsApp doesn't post
     * a notification for your own outgoing texts).  Only imported chats
     * set this field based on the user's "Which one is you?" selection.
     */
    val isFromMe: Boolean = false,

    /** True when the message is a WhatsApp sticker (image/webp, no caption). */
    val isSticker: Boolean = false,

    /**
     * Phone number extracted from EXTRA_PEOPLE_LIST (tel: URI prefix stripped),
     * when WhatsApp includes it.  Null otherwise.
     */
    val senderPhone: String? = null,

    /**
     * "WA" for com.whatsapp, "WA_BIZ" for com.whatsapp.w4b,
     * "IMPORT" for chat-export imports.
     */
    val appVariant: String = "WA",

    /**
     * Comma-separated list of extra keys present in the raw notification bundle.
     * Stored purely for debugging / future forensic recovery.
     * Values are intentionally NOT stored to protect user privacy.
     */
    val rawNotificationExtras: String? = null,

    /**
     * If this message is a reply, stores the sender of the quoted message.
     */
    val replyToSender: String? = null,

    /**
     * If this message is a reply, stores a snippet of the quoted text.
     */
    val replyToText: String? = null,

    /**
     * Emojis reacted to this message (e.g. "❤️,👍").
     * For live notifications, reactions often arrive as separate status updates.
     */
    val reactions: String? = null,

    /**
     * True if the message has been "seen" by the user in the backup app.
     * New incoming messages are false by default.
     */
    val isReadMessage: Boolean = false,

    /**
     * For call-type messages, indicates whether the user has viewed the call entry.
     * New incoming calls start as false. When the user opens the call thread, this
     * is set to true so the badge count can be cleared.
     */
    val isReadCall: Boolean = false,

    /**
     * ID of the device that captured this message.
     * Used for multi-device synchronization to identify the source.
     */
    val deviceId: String? = null
)
