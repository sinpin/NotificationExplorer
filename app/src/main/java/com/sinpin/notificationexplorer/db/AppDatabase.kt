package com.sinpin.notificationexplorer.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MessageEntity::class, ChatMetadataEntity::class],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        /**
         * Migration 2→3: adds the isReadCall column.
         */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE messages ADD COLUMN isReadCall INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Migration 3→4: clean up "(N messages)" suffixes.
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                val digits = listOf(
                    "0", "1", "2", "3", "4", "5", "6", "7", "8", "9",
                    "٠", "١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩",
                    "۰", "۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹"
                )
                for (d in digits) {
                    val pattern = "($d"
                    database.execSQL(
                        """
                        UPDATE messages
                        SET conversationTitle = TRIM(SUBSTR(conversationTitle, 1, INSTR(conversationTitle, '$pattern') - 1))
                        WHERE conversationTitle IS NOT NULL AND INSTR(conversationTitle, '$pattern') > 0
                        """.trimIndent()
                    )
                }
            }
        }

        /**
         * Migration 4→5: clean up "GroupName: SenderName" format.
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    UPDATE messages
                    SET conversationTitle = TRIM(SUBSTR(conversationTitle, 1, INSTR(conversationTitle, ':') - 1))
                    WHERE conversationTitle IS NOT NULL AND INSTR(conversationTitle, ':') > 0
                    """.trimIndent()
                )
            }
        }

        /**
         * Migration 5→6: Normalize whitespaces.
         */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    UPDATE messages
                    SET conversationTitle = TRIM(REPLACE(REPLACE(REPLACE(conversationTitle, '  ', ' '), '  ', ' '), '  ', ' '))
                    WHERE conversationTitle LIKE '%  %'
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    DELETE FROM messages 
                    WHERE id NOT IN (
                        SELECT MIN(id)
                        FROM messages
                        GROUP BY conversationTitle, sender, IFNULL(messageText, ''), packageName, (timestamp / 10000)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Migration 6→7: Deep clean invisible characters and re-deduplicate.
         * Targets LRM (\u200E), RLM (\u200F), and other zero-width characters.
         */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Remove common invisible characters (Unicode literals)
                val invisibleChars = listOf("\u200E", "\u200F", "\u200B", "\u200C", "\u200D", "\uFEFF")
                for (char in invisibleChars) {
                    database.execSQL("UPDATE messages SET conversationTitle = REPLACE(conversationTitle, '$char', '') WHERE conversationTitle LIKE '%$char%'")
                }
                
                // Final whitespace normalization
                database.execSQL("UPDATE messages SET conversationTitle = TRIM(conversationTitle) WHERE conversationTitle IS NOT NULL")

                // Remove duplicate messages that might have appeared after merging threads
                database.execSQL(
                    """
                    DELETE FROM messages 
                    WHERE id NOT IN (
                        SELECT MIN(id)
                        FROM messages
                        GROUP BY conversationTitle, sender, IFNULL(messageText, ''), packageName, (timestamp / 10000)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Migration 7→8: adds the deviceId column.
         */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE messages ADD COLUMN deviceId TEXT DEFAULT NULL")
            }
        }

        /**
         * Migration 8→9: fixes existing data for Gmail, Outlook, Finance, and HouseSigma
         */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Fix Gmail
                database.query("SELECT id, messageText FROM messages WHERE packageName = 'com.google.android.gm' AND conversationTitle = 'Gmail'").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val text = cursor.getString(1) ?: ""
                        val lines = text.split('\n')
                        if (lines.isNotEmpty() && lines[0].isNotBlank()) {
                            val newTitle = lines[0].trim()
                            database.execSQL("UPDATE messages SET conversationTitle = ? WHERE id = ?", arrayOf(newTitle, id))
                        }
                    }
                }

                // Fix Outlook
                database.query("SELECT id, conversationTitle, messageText FROM messages WHERE packageName = 'com.microsoft.office.outlook'").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val oldTitle = cursor.getString(1) ?: ""
                        val text = cursor.getString(2) ?: ""
                        val lines = text.split('\n')
                        if (lines.isNotEmpty() && lines[0].isNotBlank()) {
                            val newTitle = lines[0].trim()
                            database.execSQL("UPDATE messages SET conversationTitle = ?, sender = ? WHERE id = ?", arrayOf(newTitle, oldTitle, id))
                        }
                    }
                }

                // Fix Finance
                val financePackages = listOf(
                    "'com.rbc.mobile.android'", "'com.td.mbna'", "'com.cibc.android.mobi'",
                    "'com.scotiabank.banking'", "'com.bmo.mobile'", "'com.interac.android.etransfer'",
                    "'com.google.android.apps.walletnfcrel'", "'com.google.android.gms'",
                    "'com.paypal.android.p2pmobile'"
                ).joinToString(",")
                database.query("SELECT id, messageText FROM messages WHERE packageName IN ($financePackages) AND conversationTitle = 'Unknown'").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val text = cursor.getString(1) ?: ""
                        val newTitle = if (text.contains(",")) text.substringBefore(",").trim() else "Finance"
                        database.execSQL("UPDATE messages SET conversationTitle = ? WHERE id = ?", arrayOf(newTitle, id))
                    }
                }

                // Fix HouseSigma
                database.query("SELECT id, conversationTitle FROM messages WHERE packageName = 'com.housesigma.android'").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val title = cursor.getString(1) ?: ""
                        if (title.contains(". ")) {
                            val newTitle = title.substringBefore(". ").trim()
                            database.execSQL("UPDATE messages SET conversationTitle = ? WHERE id = ?", arrayOf(newTitle, id))
                        }
                    }
                }

                // NOTE: Keyword-based _IMPORTANT cleanup is handled dynamically
                // in NotificationExplorerApp.onCreate() using SettingsManager keywords,
                // so that it always reflects the user's actual configured keywords.
                // We still perform a basic one-time strip of the 'mentioned you' preservation here.
                database.execSQL(
                    """
                    UPDATE messages
                    SET messageType = REPLACE(messageType, '_IMPORTANT', '')
                    WHERE messageType LIKE '%_IMPORTANT'
                    AND LOWER(messageText) NOT LIKE '%mentioned you%';
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "wa_messages.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }

        /**
         * Dynamically strip _IMPORTANT from old messages that no longer match any of
         * the user's configured keywords (read from SettingsManager at runtime).
         * Also re-tags messages that DO match a keyword but are not flagged yet.
         * Call once on app startup, on a background thread.
         */
        suspend fun runKeywordCleanup(context: android.content.Context) {
            val db = getInstance(context)
            val keywords = com.sinpin.notificationexplorer.settings.SettingsManager
                .getImportantKeywords(context)
                .map { it.trim() }
                .filter { it.isNotBlank() }

            // Build the WHERE clause to detect any keyword match
            val keywordConditions = if (keywords.isEmpty()) {
                "0" // no keywords => no matches
            } else {
                keywords.joinToString(" OR ") { kw ->
                    val escaped = kw.replace("'", "''") // escape SQL single quotes
                    "(messageText LIKE '%$escaped%' OR sender LIKE '%$escaped%')"
                }
            }

            // Strip _IMPORTANT from messages that match neither keywords nor 'mentioned you'
            db.openHelper.writableDatabase.execSQL(
                """
                UPDATE messages
                SET messageType = REPLACE(messageType, '_IMPORTANT', '')
                WHERE messageType LIKE '%_IMPORTANT'
                AND LOWER(messageText) NOT LIKE '%mentioned you%'
                AND NOT ($keywordConditions);
                """.trimIndent()
            )

            // Re-tag messages that contain a keyword but are NOT yet flagged
            if (keywords.isNotEmpty()) {
                db.openHelper.writableDatabase.execSQL(
                    """
                    UPDATE messages
                    SET messageType = messageType || '_IMPORTANT'
                    WHERE messageType NOT LIKE '%_IMPORTANT'
                    AND ($keywordConditions);
                    """.trimIndent()
                )
            }
        }
    }
}
