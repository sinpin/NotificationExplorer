package com.example.notificationexplorer

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.notificationexplorer.db.MessageEntity

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportUtils {

    /**
     * Sanitises a string so it only contains characters the Helvetica
     * PDF font can render without crashing. Emojis and other characters
     * above U+00FF are replaced with their Unicode escape sequences.
     */
    private fun sanitizeForPdf(text: String): String {
        val sb = StringBuilder()
        for (ch in text) {
            when {
                ch.code <= 0xFF -> sb.append(ch)       // Latin-1 — safe for Helvetica
                ch == '\n'      -> sb.append('\n')
                else            -> sb.append("[U+${ch.code.toString(16).uppercase()}]")
            }
        }
        return sb.toString()
    }

    private fun safeFileName(title: String): String =
        title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)

    // ── TXT Export ────────────────────────────────────────────────────────────

    fun exportChatAsTxt(context: Context, title: String, messages: List<MessageEntity>) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Generating TXT export…", Toast.LENGTH_SHORT).show()
                }

                val fileName = "WhatsApp Chat with ${safeFileName(title)}.txt"
                val tempFile = File(context.cacheDir, fileName)
                
                val sdf = SimpleDateFormat("M/d/yy, h:mm a", Locale.getDefault())
                val sb = java.lang.StringBuilder()
                
                for (msg in messages) {
                    val dateStr = sdf.format(Date(msg.postTime))
                    val sender = msg.sender ?: "Unknown"
                    val content = when {
                        !msg.messageText.isNullOrBlank() -> msg.messageText
                        msg.isSticker -> "Sticker"
                        msg.messageType == "IMAGE" -> "image omitted"
                        msg.messageType == "VIDEO" -> "video omitted"
                        msg.messageType == "AUDIO" -> "audio omitted"
                        msg.messageType == "DOCUMENT" -> "document omitted"
                        msg.messageType.startsWith("CALL_") -> "Call"
                        else -> msg.messageType
                    }
                    sb.append("[$dateStr] $sender: $content\n")
                }

                tempFile.writeText(sb.toString())

                withContext(Dispatchers.Main) {
                    shareFile(context, tempFile, "text/plain", "Chat Export: $title")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "TXT export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // ── JSON Export ───────────────────────────────────────────────────────────

    fun exportChatAsJson(context: Context, title: String, messages: List<MessageEntity>) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Generating JSON export…", Toast.LENGTH_SHORT).show()
                }

                val fileName = "Export_${safeFileName(title)}.json"
                val tempFile = File(context.cacheDir, fileName)

                val jsonArray = JSONArray()
                for (msg in messages) {
                    jsonArray.put(JSONObject().apply {
                        put("sender",        msg.sender)
                        put("senderPhone",   msg.senderPhone)
                        put("messageText",   msg.messageText)
                        put("timestamp",     msg.timestamp)
                        put("postTime",      msg.postTime)
                        put("replyToSender", msg.replyToSender)
                        put("replyToText",   msg.replyToText)
                        put("reactions",     msg.reactions)
                    })
                }

                val root = JSONObject().apply {
                    put("chatTitle",  title)
                    put("exportDate", System.currentTimeMillis())
                    put("messages",   jsonArray)
                }

                tempFile.writeText(root.toString(4))

                withContext(Dispatchers.Main) {
                    shareFile(context, tempFile, "application/json", "Chat Export: $title")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "JSON export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // ── Global JSON Export ────────────────────────────────────────────────────

    fun exportAllChatsAsJson(context: Context, db: com.example.notificationexplorer.db.AppDatabase) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Generating Global JSON export…", Toast.LENGTH_SHORT).show()
                }

                val messages = db.messageDao().getAll().first()
                
                val fileName = "Export_All_Chats.json"
                val tempFile = File(context.cacheDir, fileName)

                val rootArray = JSONArray()
                
                // Group by conversationTitle
                val groupedMessages = messages.groupBy { it.conversationTitle ?: "Unknown" }

                for ((threadTitle, threadMessages) in groupedMessages) {
                    val jsonArray = JSONArray()
                    for (msg in threadMessages) {
                        jsonArray.put(JSONObject().apply {
                            put("sender",        msg.sender)
                            put("senderPhone",   msg.senderPhone)
                            put("messageText",   msg.messageText)
                            put("timestamp",     msg.timestamp)
                            put("postTime",      msg.postTime)
                            put("replyToSender", msg.replyToSender)
                            put("replyToText",   msg.replyToText)
                            put("reactions",     msg.reactions)
                        })
                    }

                    rootArray.put(JSONObject().apply {
                        put("chatTitle", threadTitle)
                        put("messages",  jsonArray)
                    })
                }

                val root = JSONObject().apply {
                    put("exportDate",  System.currentTimeMillis())
                    put("totalThreads", groupedMessages.size)
                    put("totalMessages", messages.size)
                    put("threads",     rootArray)
                }

                tempFile.writeText(root.toString(4))

                withContext(Dispatchers.Main) {
                    shareFile(context, tempFile, "application/json", "Global Chat Export")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Global JSON export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // ── Folder JSON Export ────────────────────────────────────────────────────

    fun exportFolderAsJson(context: Context, folderName: String, messages: List<MessageEntity>) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Generating $folderName export…", Toast.LENGTH_SHORT).show()
                }

                val fileName = "Export_${safeFileName(folderName)}.json"
                val tempFile = File(context.cacheDir, fileName)

                val rootArray = JSONArray()
                val groupedMessages = messages.groupBy { it.conversationTitle ?: "Unknown" }

                for ((threadTitle, threadMessages) in groupedMessages) {
                    val jsonArray = JSONArray()
                    for (msg in threadMessages) {
                        jsonArray.put(JSONObject().apply {
                            put("sender",        msg.sender)
                            put("senderPhone",   msg.senderPhone)
                            put("messageText",   msg.messageText)
                            put("timestamp",     msg.timestamp)
                            put("postTime",      msg.postTime)
                            put("replyToSender", msg.replyToSender)
                            put("replyToText",   msg.replyToText)
                            put("reactions",     msg.reactions)
                        })
                    }

                    rootArray.put(JSONObject().apply {
                        put("chatTitle", threadTitle)
                        put("messages",  jsonArray)
                    })
                }

                val root = JSONObject().apply {
                    put("folderName",  folderName)
                    put("exportDate",  System.currentTimeMillis())
                    put("totalThreads", groupedMessages.size)
                    put("totalMessages", messages.size)
                    put("threads",     rootArray)
                }

                tempFile.writeText(root.toString(4))

                withContext(Dispatchers.Main) {
                    shareFile(context, tempFile, "application/json", "$folderName Export")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Folder export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }



    // ── Share helper ──────────────────────────────────────────────────────────

    private fun shareFile(context: Context, file: File, mimeType: String, subject: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Export Chat")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
