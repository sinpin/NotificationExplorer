package com.sinpin.notificationexplorer.db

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

    @Query("SELECT * FROM messages ORDER BY id ASC")
    suspend fun getAllMessagesSynchronously(): List<MessageEntity>

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()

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
            ) AS lastText,
            (
                SELECT messageType
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastMessageType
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
            ) AS lastText,
            (
                SELECT messageType
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastMessageType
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
            ) AS lastText,
            (
                SELECT messageType
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastMessageType
        FROM messages
        WHERE packageName NOT IN (
            'com.whatsapp', 'com.whatsapp.w4b',
            'com.google.android.apps.messaging', 'com.android.messaging', 'com.samsung.android.messaging',
            'org.telegram.messenger', 'org.telegram.messenger.web', 'org.telegram.plus', 'org.thunderdog.challegram',
            'com.google.android.gm', 'com.microsoft.teams', 'com.microsoft.office.outlook',
            'com.housesigma.android',
            'com.rbc.mobile.android', 'com.td.mbna', 'com.cibc.android.mobi',
            'com.scotiabank.banking', 'com.bmo.mobile', 'com.interac.android.etransfer',
            'com.google.android.apps.walletnfcrel', 'com.google.android.gms',
            'com.paypal.android.p2pmobile'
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
                SELECT messageText
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                  AND m2.messageType LIKE 'CALL_%'
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastText,
            (
                SELECT messageType
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                  AND m2.messageType LIKE 'CALL_%'
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastMessageType
        FROM messages
        WHERE messageType LIKE 'CALL_%'
        GROUP BY conversationTitle, packageName
        ORDER BY lastTime DESC
        """
    )
    fun getCallConversationSummaries(): Flow<List<ConversationSummary>>

    /**
     * Returns one summary row per conversation that has at least one _IMPORTANT message.
     */
    @Query(
        """
        SELECT
            conversationTitle,
            packageName,
            SUM(CASE WHEN isReadMessage = 0 AND isFromMe = 0 AND messageType LIKE '%_IMPORTANT' THEN 1 ELSE 0 END) AS cnt,
            MAX(postTime) AS lastTime,
            (
                SELECT COALESCE(messageText, '[' || LOWER(messageType) || ']')
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                  AND m2.messageType LIKE '%_IMPORTANT'
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastText,
            (
                SELECT messageType
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                  AND m2.messageType LIKE '%_IMPORTANT'
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastMessageType
        FROM messages
        WHERE messageType LIKE '%_IMPORTANT'
        GROUP BY conversationTitle, packageName
        ORDER BY lastTime DESC
        """
    )
    fun getImportantConversationSummaries(): Flow<List<ConversationSummary>>

    @Query("SELECT COUNT(*) FROM messages WHERE isReadMessage = 0 AND isFromMe = 0 AND messageType NOT LIKE 'CALL_%'")
    fun getTotalUnreadCount(): Flow<Int>

    @Query("UPDATE messages SET isReadMessage = 1 WHERE isReadMessage = 0")
    suspend fun markAllMessagesAsRead()

    @Query("SELECT * FROM messages WHERE conversationTitle = :title AND packageName = :packageName ORDER BY postTime ASC")
    fun getMessagesForConversation(title: String?, packageName: String): Flow<List<MessageEntity>>

    @Query("UPDATE messages SET isReadMessage = 1 WHERE conversationTitle = :title AND packageName = :packageName AND isReadMessage = 0")
    suspend fun markAsRead(title: String?, packageName: String)

    @Query("UPDATE messages SET isReadMessage = 1 WHERE packageName IN (:packageNames) AND isReadMessage = 0")
    suspend fun markFolderAsRead(packageNames: List<String>)

    @Query("UPDATE messages SET isReadMessage = 1 WHERE packageName NOT IN (:packageNames) AND isReadMessage = 0")
    suspend fun markOtherFolderAsRead(packageNames: List<String>)

    /** Mark all call entries in this conversation as read (viewed). */
    @Query("UPDATE messages SET isReadCall = 1 WHERE conversationTitle = :title AND packageName = :packageName AND messageType LIKE 'CALL_%' AND isReadCall = 0")
    suspend fun markCallAsRead(title: String?, packageName: String)

    @Query("UPDATE messages SET isReadCall = 1 WHERE messageType LIKE 'CALL_%' AND isReadCall = 0")
    suspend fun markAllCallsAsRead()

    @Query("UPDATE messages SET isReadCall = 1 WHERE messageType IN ('CALL_BLOCKED', 'CALL_REJECTED') AND isReadCall = 0")
    suspend fun markAllBlockedCallsAsRead()

    @Query("UPDATE messages SET isReadMessage = 1 WHERE messageType LIKE '%_IMPORTANT' AND isReadMessage = 0")
    suspend fun markImportantAsRead()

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
        SELECT id FROM messages 
        WHERE conversationTitle = :title 
          AND sender = :sender 
          AND messageText IS :text 
          AND timestamp >= :minTime 
          AND timestamp <= :maxTime
        LIMIT 1
        """
    )
    suspend fun findSimilarId(title: String?, sender: String?, text: String?, minTime: Long, maxTime: Long): Long?

    /** Fetch a single message by its dedupe key. */
    @Query("SELECT * FROM messages WHERE dedupeKey = :key LIMIT 1")
    suspend fun getByDedupeKey(key: String): MessageEntity?

    /** Fetch a single message by its primary key. */
    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MessageEntity?

    /** Upgrade the mediaPath of an existing message (partial → complete media). */
    @Query("UPDATE messages SET mediaPath = :path WHERE id = :id")
    suspend fun updateMediaPath(id: Long, path: String)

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

    @Query("SELECT DISTINCT conversationTitle FROM messages")
    suspend fun getAllUniqueTitles(): List<String>

    @Query("UPDATE messages SET conversationTitle = :newTitle WHERE conversationTitle = :oldTitle")
    suspend fun updateConversationTitle(oldTitle: String, newTitle: String)

    @Query("UPDATE messages SET conversationTitle = :newTitle, sender = :newSender WHERE id = :id")
    suspend fun updateTeamsMessage(id: Long, newTitle: String?, newSender: String?)

    @Query(
        """
        DELETE FROM messages 
        WHERE id NOT IN (
            SELECT MIN(id)
            FROM messages
            GROUP BY deviceId, conversationTitle, sender, IFNULL(messageText, ''), packageName, (timestamp / 10000)
        )
        """
    )
    suspend fun deduplicate()

    // ── Chat Metadata ─────────────────────────────────────────────────────────

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMetadata(metadata: ChatMetadataEntity)

    @Query("SELECT * FROM chat_metadata WHERE conversationTitle = :title")
    fun getChatMetadata(title: String): Flow<ChatMetadataEntity?>

    @Query("SELECT * FROM messages WHERE conversationTitle = 'System Messages' ORDER BY postTime DESC LIMIT 1")
    suspend fun getLastSystemMessage(): MessageEntity?

    @Query("UPDATE messages SET messageText = :text, timestamp = :timestamp, postTime = :postTime, dedupeKey = :dedupeKey WHERE id = :id")
    suspend fun updateMessage(id: Long, text: String?, timestamp: Long, postTime: Long, dedupeKey: String)

    /** Promote a call's messageType (e.g. CALL_ONGOING → CALL_MISSED). */
    @Query("UPDATE messages SET messageType = :type WHERE id = :id")
    suspend fun updateCallType(id: Long, type: String)

    @Query("SELECT * FROM messages WHERE packageName IN (:packages) ORDER BY postTime DESC")
    fun getMessagesForPackages(packages: List<String>): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE packageName NOT IN (:packages) AND messageType NOT LIKE 'CALL_%' ORDER BY postTime DESC")
    fun getMessagesExcludingPackages(packages: List<String>): Flow<List<MessageEntity>>

    @Query("DELETE FROM messages WHERE messageType LIKE 'CALL_%'")
    suspend fun clearAllCalls()

    /**
     * Finds the most recent call row for a given caller posted after [afterTime].
     * Used to update CALL_ONGOING notifications in-place instead of inserting duplicates.
     */
    @Query(
        """
        SELECT * FROM messages
        WHERE conversationTitle = :callerName
          AND packageName = :packageName
          AND messageType LIKE 'CALL_%'
          AND postTime >= :afterTime
        ORDER BY postTime DESC
        LIMIT 1
        """
    )
    suspend fun findLatestCallForCaller(callerName: String, packageName: String, afterTime: Long): MessageEntity?

    /**
     * One-time cleanup: removes duplicate call rows, keeping the most recent one per
     * (callerName, packageName, callType, 5-minute time bucket).
     * Run on app startup to fix existing duplicates in the DB.
     */
    @Query(
        """
        DELETE FROM messages
        WHERE messageType LIKE 'CALL_%'
          AND id NOT IN (
            SELECT MAX(id)
            FROM messages
            WHERE messageType LIKE 'CALL_%'
            GROUP BY conversationTitle, packageName, messageType, (postTime / 300000)
          )
        """
    )
    suspend fun cleanupDuplicateCalls()

    // ── Blocked Calls ─────────────────────────────────────────────────────────

    @Query(
        """
        SELECT
            conversationTitle,
            packageName,
            SUM(CASE WHEN isReadCall = 0 THEN 1 ELSE 0 END) AS cnt,
            MAX(postTime) AS lastTime,
            (
                SELECT messageText
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                  AND m2.messageType IN ('CALL_BLOCKED', 'CALL_REJECTED')
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastText,
            (
                SELECT messageType
                FROM messages m2
                WHERE m2.conversationTitle = messages.conversationTitle AND m2.packageName = messages.packageName
                  AND m2.messageType IN ('CALL_BLOCKED', 'CALL_REJECTED')
                ORDER BY m2.postTime DESC
                LIMIT 1
            ) AS lastMessageType
        FROM messages
        WHERE messageType IN ('CALL_BLOCKED', 'CALL_REJECTED')
        GROUP BY conversationTitle, packageName
        ORDER BY lastTime DESC
        """
    )
    fun getBlockedConversationSummaries(): Flow<List<ConversationSummary>>

    @Query("SELECT COUNT(*) FROM messages WHERE messageType IN ('CALL_BLOCKED', 'CALL_REJECTED')")
    fun getBlockedCallCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM messages WHERE messageType IN ('CALL_BLOCKED', 'CALL_REJECTED') AND isReadCall = 0")
    fun getUnreadBlockedCallCount(): Flow<Int>

    @Query("DELETE FROM messages WHERE messageType IN ('CALL_BLOCKED', 'CALL_REJECTED')")
    suspend fun clearBlockedCalls()

    // ── Folder Search ─────────────────────────────────────────────────────────

    @Query(
        """
        SELECT * FROM messages 
        WHERE packageName IN (:packages) 
          AND (messageText LIKE '%' || :query || '%' OR sender LIKE '%' || :query || '%')
        ORDER BY postTime DESC
        """
    )
    fun searchInPackages(packages: List<String>, query: String): Flow<List<MessageEntity>>

    @Query(
        """
        SELECT * FROM messages 
        WHERE messageType LIKE 'CALL_%'
          AND (messageText LIKE '%' || :query || '%' OR sender LIKE '%' || :query || '%')
        ORDER BY postTime DESC
        """
    )
    fun searchInCalls(query: String): Flow<List<MessageEntity>>

    @Query(
        """
        SELECT * FROM messages 
        WHERE messageType IN ('CALL_BLOCKED', 'CALL_REJECTED')
          AND (messageText LIKE '%' || :query || '%' OR sender LIKE '%' || :query || '%')
        ORDER BY postTime DESC
        """
    )
    fun searchInBlockedCalls(query: String): Flow<List<MessageEntity>>

    @Query(
        """
        SELECT * FROM messages 
        WHERE messageType LIKE '%_IMPORTANT'
          AND (messageText LIKE '%' || :query || '%' OR sender LIKE '%' || :query || '%')
        ORDER BY postTime DESC
        """
    )
    fun searchInImportant(query: String): Flow<List<MessageEntity>>

    @Query(
        """
        SELECT * FROM messages 
        WHERE packageName NOT IN (:packages) AND messageType NOT LIKE 'CALL_%'
          AND (messageText LIKE '%' || :query || '%' OR sender LIKE '%' || :query || '%')
        ORDER BY postTime DESC
        """
    )
    fun searchExcludingPackages(packages: List<String>, query: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE appVariant IN ('SMS', 'CALLS', 'PHONE')")
    suspend fun getSmsAndCallMessages(): List<MessageEntity>

    @Query("UPDATE messages SET conversationTitle = :title, sender = :sender, packageName = :pkg WHERE id = :id")
    suspend fun updateSmsOrCallMessage(id: Long, title: String, sender: String, pkg: String)
}
