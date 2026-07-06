package com.example.notificationexplorer.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: MessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(messages: List<MessageEntity>)

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE dedupeKey = :key)")
    suspend fun exists(key: String): Boolean

    @Query("SELECT * FROM messages ORDER BY postTime DESC")
    fun getAll(): Flow<List<MessageEntity>>

    /**
     * Returns one summary row per conversation, ordered newest-first.
     */
    @Query(
        """
        SELECT
            conversationTitle,
            packageName,
            SUM(CASE WHEN isReadMessage = 0 AND isFromMe = 0 THEN 1 ELSE 0 END) AS cnt,
            MAX(postTime) AS lastTime,
            (
                SELECT COALESCE(messageText, '[' || LOWER(messageType) || ']')
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastText
        FROM messages
        GROUP BY conversationTitle, packageName
        ORDER BY lastTime DESC
        """
    )
    fun getConversationSummaries(): Flow<List<ConversationSummary>>

    /**
     * Returns summary rows filtered by list of package names.
     */
    @Query(
        """
        SELECT
            conversationTitle,
            packageName,
            SUM(CASE WHEN isReadMessage = 0 AND isFromMe = 0 THEN 1 ELSE 0 END) AS cnt,
            MAX(postTime) AS lastTime,
            (
                SELECT COALESCE(messageText, '[' || LOWER(messageType) || ']')
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastText
        FROM messages
        WHERE packageName IN (:packageNames)
        GROUP BY conversationTitle, packageName
        ORDER BY lastTime DESC
        """
    )
    fun getConversationSummariesForPackage(packageNames: List<String>): Flow<List<ConversationSummary>>

    /**
     * Returns summary rows for package names not in any known folder.
     */
    @Query(
        """
        SELECT
            conversationTitle,
            packageName,
            SUM(CASE WHEN isReadMessage = 0 AND isFromMe = 0 THEN 1 ELSE 0 END) AS cnt,
            MAX(postTime) AS lastTime,
            (
                SELECT COALESCE(messageText, '[' || LOWER(messageType) || ']')
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastText
        FROM messages
        WHERE packageName NOT IN (
            'com.whatsapp', 'com.whatsapp.w4b',
            'com.google.android.apps.messaging', 'com.android.messaging', 'com.samsung.android.messaging',
            'org.telegram.messenger', 'org.telegram.messenger.web', 'org.telegram.plus'
        )
        GROUP BY conversationTitle, packageName
        ORDER BY lastTime DESC
        """
    )
    fun getOtherConversationSummaries(): Flow<List<ConversationSummary>>

    /**
     * Returns one summary row per caller for call-type messages (CALL_*).
     * cnt = number of UNREAD calls for that conversation.
     */
    @Query(
        """
        SELECT
            conversationTitle,
            packageName,
            SUM(CASE WHEN isReadCall = 0 THEN 1 ELSE 0 END) AS cnt,
            MAX(postTime) AS lastTime,
            (
                SELECT messageType
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                  AND m2.messageType LIKE 'CALL_%'
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastText
        FROM messages
        WHERE messageType LIKE 'CALL_%'
        GROUP BY conversationTitle, packageName
        ORDER BY lastTime DESC
        """
    )
    fun getCallConversationSummaries(): Flow<List<ConversationSummary>>

    @Query("SELECT * FROM messages WHERE conversationTitle = :title AND packageName = :packageName ORDER BY postTime ASC")
    fun getMessagesForConversation(title: String?, packageName: String): Flow<List<MessageEntity>>

    @Query("UPDATE messages SET isReadMessage = 1 WHERE conversationTitle = :title AND packageName = :packageName AND isReadMessage = 0")
    suspend fun markAsRead(title: String?, packageName: String)

    /** Mark all call entries in this conversation as read (viewed). */
    @Query("UPDATE messages SET isReadCall = 1 WHERE conversationTitle = :title AND packageName = :packageName AND messageType LIKE 'CALL_%' AND isReadCall = 0")
    suspend fun markCallAsRead(title: String?, packageName: String)

    @Query(
        """
        SELECT * FROM messages 
        WHERE conversationTitle = :title AND packageName = :packageName
          AND (messageText LIKE '%' || :query || '%' OR sender LIKE '%' || :query || '%')
        ORDER BY postTime ASC
        """
    )
    fun searchInConversation(title: String?, packageName: String, query: String): Flow<List<MessageEntity>>

    @Query("SELECT DISTINCT sender FROM messages WHERE conversationTitle = :title AND packageName = :packageName AND sender IS NOT NULL")
    fun getParticipants(title: String?, packageName: String): Flow<List<String>>

    @Query("SELECT senderPhone FROM messages WHERE conversationTitle = :title AND packageName = :packageName AND sender = :sender AND senderPhone IS NOT NULL LIMIT 1")
    suspend fun getSenderPhone(title: String?, packageName: String, sender: String?): String?

    /** Delete a single message by its primary key. */
    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessageById(id: Long)

    /** Delete all messages for a conversation (keeps the thread stub). */
    @Query("DELETE FROM messages WHERE conversationTitle = :title AND packageName = :packageName")
    suspend fun deleteConversation(title: String?, packageName: String)

    /** Clear messages but leave a system placeholder so the thread still appears. */
    @Query("DELETE FROM messages WHERE conversationTitle = :title AND packageName = :packageName")
    suspend fun clearConversation(title: String?, packageName: String)

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM messages 
            WHERE conversationTitle = :title 
              AND sender = :sender 
              AND messageText IS :text 
              AND timestamp >= :minTime 
              AND timestamp <= :maxTime
        )
        """
    )
    suspend fun existsSimilar(title: String?, sender: String?, text: String?, minTime: Long, maxTime: Long): Boolean

    /**
     * Best-effort deletion tagging: when a "This message was deleted" notice
     * arrives, mark the most recent un-tagged message from the same chat/sender.
     */
    @Query(
        """
        UPDATE messages SET deletionDetected = 1
        WHERE id = (
            SELECT id FROM messages
            WHERE conversationTitle = :title
              AND sender = :sender
              AND deletionDetected = 0
              AND postTime < :beforeTime
            ORDER BY postTime DESC LIMIT 1
        )
        """
    )
    suspend fun markPreviousAsDeleted(title: String?, sender: String?, beforeTime: Long)

    @Query(
        """
        SELECT * FROM messages
        WHERE messageText LIKE '%' || :query || '%'
           OR conversationTitle LIKE '%' || :query || '%'
           OR sender LIKE '%' || :query || '%'
        ORDER BY postTime DESC
        """
    )
    fun search(query: String): Flow<List<MessageEntity>>

    /**
     * All call-type messages ordered by most-recent-first.
     */
    @Query(
        """
        SELECT * FROM messages
        WHERE messageType LIKE 'CALL_%'
        ORDER BY postTime DESC
        """
    )
    fun getAllCalls(): Flow<List<MessageEntity>>

    @Query("SELECT COUNT(*) FROM messages WHERE messageType LIKE 'CALL_%'")
    fun getTotalCallCount(): Flow<Int>

    /** Total unread call count across all packages. */
    @Query("SELECT COUNT(*) FROM messages WHERE messageType LIKE 'CALL_%' AND isReadCall = 0")
    fun getUnreadCallCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM messages")
    fun getTotalCount(): Flow<Int>

    // ── Chat Metadata ─────────────────────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMetadata(metadata: ChatMetadataEntity)

    @Query("SELECT * FROM chat_metadata WHERE conversationTitle = :title")
    fun getChatMetadata(title: String): Flow<ChatMetadataEntity?>

    @Query("SELECT * FROM messages WHERE conversationTitle = 'System Messages' ORDER BY postTime DESC LIMIT 1")
    suspend fun getLastSystemMessage(): MessageEntity?

    @Query("UPDATE messages SET messageText = :text, timestamp = :timestamp, postTime = :postTime, dedupeKey = :dedupeKey WHERE id = :id")
    suspend fun updateMessage(id: Long, text: String?, timestamp: Long, postTime: Long, dedupeKey: String)
}
