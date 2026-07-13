package com.example.notificationexplorer.db

/**
 * Projection used by [MessageDao.getConversationSummaries].
 * Each row represents one chat thread in the conversations list.
 */
data class ConversationSummary(
    val conversationTitle: String?,
    val packageName: String,
    val cnt: Int,
    val lastTime: Long,
    /** Text or type-label of the most recent message, for the snippet preview. */
    val lastText: String?,
    /** The actual messageType of the most recent message, so the UI knows if it's a call/etc. */
    val lastMessageType: String?
)
