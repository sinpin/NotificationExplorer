package com.example.notificationexplorer

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.notificationexplorer.db.MessageEntity
import com.lowagie.text.Document
import com.lowagie.text.Element
import com.lowagie.text.FontFactory
import com.lowagie.text.Paragraph
import com.lowagie.text.pdf.PdfWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
                        put("id",                msg.id)
                        put("packageName",       msg.packageName)
                        put("conversationTitle", msg.conversationTitle)
                        put("sender",            msg.sender)
                        put("senderPhone",       msg.senderPhone)
                        put("messageText",       msg.messageText)
                        put("messageType",       msg.messageType)
                        put("timestamp",         msg.timestamp)
                        put("postTime",          msg.postTime)
                        put("isFromMe",          msg.isFromMe)
                        put("isSticker",         msg.isSticker)
                        put("replyToSender",     msg.replyToSender)
                        put("replyToText",       msg.replyToText)
                        put("reactions",         msg.reactions)
                        put("deletionDetected",  msg.deletionDetected)
                    })
                }

                val root = JSONObject().apply {
                    put("chatTitle",   title)
                    put("exportDate",  System.currentTimeMillis())
                    put("messageCount", messages.size)
                    put("messages",    jsonArray)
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

    // ── PDF Export ────────────────────────────────────────────────────────────

    fun exportChatAsPdf(context: Context, title: String, messages: List<MessageEntity>) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Generating PDF…", Toast.LENGTH_SHORT).show()
                }

                val fileName = "Export_${safeFileName(title)}.pdf"
                val tempFile = File(context.cacheDir, fileName)
                val dateFormat = SimpleDateFormat("dd/MM/yyyy, HH:mm", Locale.getDefault())

                // Use standard Helvetica — guaranteed to be embedded and crash-free.
                // Non-Latin characters are sanitised to safe ASCII escapes before adding.
                val titleFont   = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18f)
                val headerFont  = FontFactory.getFont(FontFactory.HELVETICA,      11f)
                val senderFont  = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10f)
                val messageFont = FontFactory.getFont(FontFactory.HELVETICA,      10f)

                val document = Document()
                PdfWriter.getInstance(document, FileOutputStream(tempFile))
                document.open()

                document.add(Paragraph(sanitizeForPdf("Chat export: $title"), titleFont).apply {
                    alignment = Element.ALIGN_CENTER
                    spacingAfter = 10f
                })
                document.add(Paragraph(
                    sanitizeForPdf("Generated on ${dateFormat.format(Date())} · ${messages.size} messages"),
                    headerFont
                ).apply {
                    alignment = Element.ALIGN_CENTER
                    spacingAfter = 20f
                })

                for (msg in messages) {
                    val dateStr = dateFormat.format(Date(msg.postTime))
                    val sender  = if (msg.isFromMe) "Me" else (msg.sender ?: "Unknown")
                    val body = when (msg.messageType.uppercase()) {
                        "TEXT"     -> msg.messageText ?: ""
                        "IMAGE"    -> "[Photo]"
                        "VIDEO"    -> "[Video]"
                        "AUDIO"    -> "[Audio message]"
                        "DOCUMENT" -> "[Document: ${msg.messageText ?: ""}]"
                        "STICKER"  -> "[Sticker]"
                        "CALL_MISSED"         -> "[Missed call]"
                        "CALL_INCOMING"       -> "[Incoming call]"
                        "CALL_OUTGOING"       -> "[Outgoing call]"
                        "CALL_VIDEO_MISSED"   -> "[Missed video call]"
                        "CALL_VIDEO_INCOMING" -> "[Incoming video call]"
                        "CALL_VIDEO_OUTGOING" -> "[Outgoing video call]"
                        else -> "[${msg.messageType.lowercase()}]"
                    }

                    val p = Paragraph().apply { spacingAfter = 5f }
                    p.add(com.lowagie.text.Chunk(sanitizeForPdf("$dateStr "), messageFont))
                    p.add(com.lowagie.text.Chunk(sanitizeForPdf("$sender: "), senderFont))
                    p.add(com.lowagie.text.Chunk(sanitizeForPdf(body), messageFont))
                    document.add(p)
                }

                document.close()

                withContext(Dispatchers.Main) {
                    shareFile(context, tempFile, "application/pdf", "Chat Export: $title")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "PDF export failed: ${e.message}", Toast.LENGTH_LONG).show()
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
