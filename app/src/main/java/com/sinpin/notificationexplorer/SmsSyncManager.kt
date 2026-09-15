package com.sinpin.notificationexplorer

import android.content.Context
import android.provider.Settings
import android.provider.Telephony
import android.util.Log
import com.sinpin.notificationexplorer.db.AppDatabase
import com.sinpin.notificationexplorer.db.MessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SmsSyncManager {
    private const val TAG = "SmsSyncManager"

    suspend fun syncSmsMessages(context: Context) {
        withContext(Dispatchers.IO) {
            try {
                if (!com.sinpin.notificationexplorer.settings.SettingsManager.isSmsSyncEnabled(context)) {
                    Log.d(TAG, "SMS sync disabled in settings; skipping.")
                    return@withContext
                }
                if (context.checkSelfPermission(android.Manifest.permission.READ_SMS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    Log.w(TAG, "READ_SMS permission not granted. Cannot sync SMS messages.")
                    return@withContext
                }

                val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
                val db = AppDatabase.getInstance(context)
                
                // Query Telephony.Sms.CONTENT_URI for all messages
                val projection = arrayOf(
                    Telephony.Sms._ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.TYPE
                )

                val cursor = context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${Telephony.Sms.DATE} DESC"
                )

                cursor?.use { c ->
                    val addressIdx = c.getColumnIndex(Telephony.Sms.ADDRESS)
                    val bodyIdx = c.getColumnIndex(Telephony.Sms.BODY)
                    val dateIdx = c.getColumnIndex(Telephony.Sms.DATE)
                    val typeIdx = c.getColumnIndex(Telephony.Sms.TYPE)

                    while (c.moveToNext()) {
                        val address = c.getString(addressIdx) ?: "Unknown"
                        val body = c.getString(bodyIdx)
                        val timestamp = c.getLong(dateIdx)
                        val type = c.getInt(typeIdx)
                        
                        val isFromMe = type == Telephony.Sms.MESSAGE_TYPE_SENT
                        val contactName = ContactUtils.resolveContactName(context, address)
                        val sender = if (isFromMe) "Me" else contactName
                        
                        val dedupeKey = "$deviceId|SMS|$address|$body|$timestamp"
                        
                        if (!db.messageDao().exists(dedupeKey)) {
                            val entity = MessageEntity(
                                packageName = "com.google.android.apps.messaging", // Generic package for SMS
                                conversationTitle = contactName,
                                sender = sender,
                                messageText = body,
                                messageType = "TEXT",
                                mediaPath = null,
                                timestamp = timestamp,
                                notificationKey = null,
                                postTime = timestamp,
                                dedupeKey = dedupeKey,
                                isFromMe = isFromMe,
                                senderPhone = address,
                                appVariant = "SMS",
                                isReadMessage = true, // Assuming they are already read if syncing from device history
                                deviceId = deviceId
                            )
                            db.messageDao().insert(entity)
                            // Upload to Firebase for multi-device sync
                            (context.applicationContext as? NotificationExplorerApp)?.firebaseSyncManager?.uploadMessage(entity)
                        }
                    }
                    Log.d(TAG, "Finished syncing SMS messages")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing SMS messages", e)
            }
        }
    }
}
