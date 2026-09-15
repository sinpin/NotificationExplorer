package com.sinpin.notificationexplorer.util

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.gson.Gson
import com.sinpin.notificationexplorer.db.AppDatabase
import com.sinpin.notificationexplorer.db.MessageEntity
import com.sinpin.notificationexplorer.settings.SettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.io.OutputStreamWriter

data class BackupData(
    val version: Int = 1,
    val settings: Map<String, Any?>,
    val messages: List<MessageEntity>
)

object BackupManager {
    private const val TAG = "BackupManager"

    suspend fun exportData(context: Context, uri: Uri): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val db = AppDatabase.getInstance(context)
                val allMessages = db.messageDao().getAllMessagesSynchronously()
                val settingsMap = SettingsManager.getAllSettingsAsMap(context)
                
                val backupData = BackupData(
                    version = 1,
                    settings = settingsMap,
                    messages = allMessages
                )
                
                val gson = Gson()
                
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    OutputStreamWriter(outputStream).use { writer ->
                        gson.toJson(backupData, writer)
                    }
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Error exporting data", e)
                false
            }
        }
    }

    suspend fun importData(context: Context, uri: Uri): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val gson = Gson()
                val rawJson = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    InputStreamReader(inputStream).readText()
                } ?: return@withContext false

                // ── Auto-detect format ──────────────────────────────────────
                // New format has "messages" array of MessageEntity.
                // Old Export_All_Chats format has "threads" array of {chatTitle, messages[]}.
                val jsonObj = com.google.gson.JsonParser.parseString(rawJson).asJsonObject

                val messages: List<MessageEntity> = if (jsonObj.has("threads")) {
                    // ── OLD FORMAT: Export_All_Chats.json ──────────────────
                    Log.i(TAG, "Detected legacy export format — converting on the fly")
                    val threadArr = jsonObj.getAsJsonArray("threads")
                    val result = mutableListOf<MessageEntity>()
                    val seen = mutableSetOf<String>()
                    for (threadEl in threadArr) {
                        val thread = threadEl.asJsonObject
                        val chatTitle = thread.get("chatTitle")?.asString?.takeIf { it != "Unknown" } ?: "Imported"
                        val pkg = guessPackageName(chatTitle)
                        val msgArr = thread.getAsJsonArray("messages") ?: continue
                        for (msgEl in msgArr) {
                            val m = msgEl.asJsonObject
                            val ts = m.get("timestamp")?.asLong ?: m.get("postTime")?.asLong ?: 0L
                            val pt = m.get("postTime")?.asLong ?: ts
                            val sender = m.get("sender")?.asString
                            val text   = m.get("messageText")?.asString
                            val dedupeKey = buildDedupeKey(chatTitle, sender, ts)
                            if (!seen.add(dedupeKey)) continue   // skip duplicates
                            result.add(
                                MessageEntity(
                                    packageName       = pkg,
                                    conversationTitle = chatTitle,
                                    sender            = sender,
                                    messageText       = text,
                                    messageType       = "TEXT",
                                    mediaPath         = null,
                                    timestamp         = ts,
                                    notificationKey   = null,
                                    postTime          = pt,
                                    dedupeKey         = dedupeKey,
                                    isFromMe          = false,
                                    appVariant        = "IMPORT"
                                )
                            )
                        }
                    }
                    result
                } else {
                    // ── NEW FORMAT: BackupData ──────────────────────────────
                    val backupData = gson.fromJson(rawJson, BackupData::class.java)
                        ?: return@withContext false

                    // Restore settings only when the backup actually contains some
                    if (backupData.settings.isNotEmpty()) {
                        SettingsManager.restoreSettingsFromMap(context, backupData.settings)
                    }
                    backupData.messages
                }

                if (messages.isEmpty()) return@withContext false

                val db = AppDatabase.getInstance(context)
                db.messageDao().insertAll(messages)
                Log.i(TAG, "Imported ${messages.size} messages successfully")
                true
            } catch (e: Exception) {
                Log.e(TAG, "Error importing data", e)
                false
            }
        }
    }

    /** Infer a package name from a well-known conversation title. */
    private fun guessPackageName(title: String): String {
        val t = title.lowercase()
        return when {
            "fongo"      in t -> "com.fongo.dellvoice"
            "textfree"   in t -> "com.pinger.textfree"
            "whatsapp"   in t -> "com.whatsapp"
            "gmail"      in t -> "com.google.android.gm"
            "outlook"    in t -> "com.microsoft.office.outlook"
            "teams"      in t -> "com.microsoft.teams"
            "messenger"  in t -> "com.facebook.orca"
            "telegram"   in t -> "org.telegram.messenger"
            "rbc"        in t -> "com.rbc.mobile.android"
            "td bank"    in t || "td "  in t -> "com.td.mbna"
            "cibc"       in t -> "com.cibc.android.mobi"
            "scotiabank" in t -> "com.scotiabank.banking"
            "bmo"        in t -> "com.bmo.mobile"
            "interac"    in t -> "com.interac.android.etransfer"
            "google pay" in t -> "com.google.android.apps.walletnfcrel"
            "paypal"     in t -> "com.paypal.android.p2pmobile"
            "housesigma" in t -> "com.housesigma.android"
            else              -> "com.legacy.import"
        }
    }

    private fun buildDedupeKey(title: String, sender: String?, ts: Long): String {
        val safe = { s: String -> s.replace(Regex("[^a-zA-Z0-9_\\-]"), "_") }
        return "IMPORT_${safe(title)}_${safe(sender ?: "null")}_$ts"
    }


    suspend fun eraseAllData(context: Context): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                // Clear DB
                val db = AppDatabase.getInstance(context)
                db.messageDao().deleteAllMessages()
                
                // Clear Settings
                SettingsManager.clearAllSettings(context)
                
                true
            } catch (e: Exception) {
                Log.e(TAG, "Error erasing all data", e)
                false
            }
        }
    }

    suspend fun exportSmsAndCalls(context: Context, uri: Uri): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val db = AppDatabase.getInstance(context)
                val smsAndCalls = db.messageDao().getSmsAndCallMessages()
                
                val backupData = BackupData(
                    version = 1,
                    settings = emptyMap(),
                    messages = smsAndCalls
                )
                
                val gson = Gson()
                
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    OutputStreamWriter(outputStream).use { writer ->
                        gson.toJson(backupData, writer)
                    }
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Error exporting SMS/Calls data", e)
                false
            }
        }
    }

    suspend fun importSmsAndCalls(context: Context, uri: Uri): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val gson = Gson()
                val rawJson = context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    InputStreamReader(inputStream).readText()
                } ?: return@withContext false

                val jsonObj = com.google.gson.JsonParser.parseString(rawJson).asJsonObject
                
                val backupData = gson.fromJson(rawJson, BackupData::class.java)
                    ?: return@withContext false

                val messages = backupData.messages
                if (messages.isEmpty()) return@withContext false

                val db = AppDatabase.getInstance(context)
                val toInsert = mutableListOf<MessageEntity>()
                for (msg in messages) {
                    if (msg.dedupeKey == null || !db.messageDao().exists(msg.dedupeKey)) {
                        toInsert.add(msg)
                    }
                }

                if (toInsert.isNotEmpty()) {
                    db.messageDao().insertAll(toInsert)
                    Log.i(TAG, "Imported ${toInsert.size} SMS/Call messages successfully")
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Error importing SMS/Calls data", e)
                false
            }
        }
    }
}
