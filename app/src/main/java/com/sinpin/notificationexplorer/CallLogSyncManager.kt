package com.sinpin.notificationexplorer

import android.content.Context
import android.provider.CallLog
import android.provider.Settings
import android.util.Log
import com.sinpin.notificationexplorer.db.AppDatabase
import com.sinpin.notificationexplorer.db.MessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CallLogSyncManager {
    private const val TAG = "CallLogSyncManager"

    suspend fun syncAllCalls(context: Context) {
        withContext(Dispatchers.IO) {
            try {
                if (!com.sinpin.notificationexplorer.settings.SettingsManager.isCallLogSyncEnabled(context)) {
                    Log.d(TAG, "Call log sync disabled in settings; skipping.")
                    return@withContext
                }
                if (context.checkSelfPermission(android.Manifest.permission.READ_CALL_LOG) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    Log.w(TAG, "READ_CALL_LOG permission not granted. Cannot sync calls.")
                    return@withContext
                }

                val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
                val db = AppDatabase.getInstance(context)
                
                // Content Resolver query for CallLog
                val projection = arrayOf(
                    CallLog.Calls._ID,
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NAME,
                    CallLog.Calls.TYPE,
                    CallLog.Calls.DATE,
                    CallLog.Calls.DURATION
                )

                val cursor = context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${CallLog.Calls.DATE} DESC"
                )

                cursor?.use { c ->
                    val numberIdx = c.getColumnIndex(CallLog.Calls.NUMBER)
                    val nameIdx = c.getColumnIndex(CallLog.Calls.CACHED_NAME)
                    val dateIdx = c.getColumnIndex(CallLog.Calls.DATE)
                    val typeIdx = c.getColumnIndex(CallLog.Calls.TYPE)
                    val durationIdx = c.getColumnIndex(CallLog.Calls.DURATION)

                    while (c.moveToNext()) {
                        val number = c.getString(numberIdx) ?: "Unknown"
                        val name = c.getString(nameIdx)
                        val timestamp = c.getLong(dateIdx)
                        val type = c.getInt(typeIdx)
                        val duration = c.getLong(durationIdx)
                        
                        val rawNameOrNum = name?.takeIf { it.isNotBlank() } ?: number
                        val contactName = ContactUtils.resolveContactName(context, rawNameOrNum)
                        val callTypeStr = when (type) {
                            CallLog.Calls.INCOMING_TYPE -> "CALL_INCOMING"
                            CallLog.Calls.OUTGOING_TYPE -> "CALL_OUTGOING"
                            CallLog.Calls.MISSED_TYPE -> "CALL_MISSED"
                            CallLog.Calls.REJECTED_TYPE -> "CALL_REJECTED"
                            CallLog.Calls.BLOCKED_TYPE -> "CALL_BLOCKED"
                            else -> "CALL_OTHER"
                        }
                        
                        val text = when (type) {
                            CallLog.Calls.INCOMING_TYPE -> "Incoming call ($duration s)"
                            CallLog.Calls.OUTGOING_TYPE -> "Outgoing call ($duration s)"
                            CallLog.Calls.MISSED_TYPE -> "Missed call"
                            CallLog.Calls.REJECTED_TYPE -> "Rejected call"
                            CallLog.Calls.BLOCKED_TYPE -> "Blocked call"
                            else -> "Call"
                        }
                        
                        val dedupeKey = "$deviceId|CALLLOG|$contactName|$callTypeStr|${timestamp / 300_000}"
                        
                        if (!db.messageDao().exists(dedupeKey)) {
                            val entity = MessageEntity(
                                packageName = "com.google.android.dialer", // Generic package for system calls
                                conversationTitle = contactName,
                                sender = contactName,
                                messageText = text,
                                messageType = callTypeStr,
                                mediaPath = null,
                                timestamp = timestamp,
                                notificationKey = null,
                                postTime = timestamp,
                                dedupeKey = dedupeKey,
                                senderPhone = number,
                                appVariant = "CALLS",
                                isReadCall = true, // Default as read for history sync
                                deviceId = deviceId
                            )
                            db.messageDao().insert(entity)
                            // Upload to Firebase for multi-device sync
                            (context.applicationContext as? NotificationExplorerApp)?.firebaseSyncManager?.uploadMessage(entity)
                        }
                    }
                    Log.d(TAG, "Finished syncing calls from CallLog")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error syncing calls from CallLog", e)
            }
        }
    }
}
