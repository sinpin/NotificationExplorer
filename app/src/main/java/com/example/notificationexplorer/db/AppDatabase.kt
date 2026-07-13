package com.example.notificationexplorer.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MessageEntity::class, ChatMetadataEntity::class],
    version = 7,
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "wa_messages.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
