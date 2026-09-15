package com.sinpin.notificationexplorer

import android.content.Context
import android.provider.Settings
import android.util.Log
import com.sinpin.notificationexplorer.db.MessageDao
import com.sinpin.notificationexplorer.db.MessageEntity
import com.google.firebase.auth.ktx.auth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.ktx.database
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FirebaseSyncManager(
    private val context: Context,
    private val messageDao: MessageDao
) {
    private val database = Firebase.database.reference
    private val auth = Firebase.auth
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)

    fun startSync() {
        val currentUser = auth.currentUser ?: return
        val userId = currentUser.uid

        // Listen for new messages from other devices
        database.child("users").child(userId).child("messages")
            .addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    scope.launch {
                        snapshot.children.forEach { child ->
                            val messageMap = child.value as? Map<*, *> ?: return@forEach
                            val remoteDeviceId = messageMap["deviceId"] as? String
                            
                            // Only process messages from OTHER devices
                            if (remoteDeviceId != deviceId) {
                                val entity = mapToEntity(messageMap)
                                messageDao.insert(entity)
                            }
                        }
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.e("FirebaseSync", "Database error: ${error.message}")
                }
            })
    }

    fun uploadMessage(message: MessageEntity) {
        val currentUser = auth.currentUser ?: return
        val userId = currentUser.uid
        
        // Use dedupeKey as the unique identifier in Firebase to avoid duplicates
        database.child("users").child(userId).child("messages")
            .child(message.dedupeKey.replace(".", "_").replace("#", "_").replace("$", "_").replace("[", "_").replace("]", "_"))
            .setValue(mapFromEntity(message))
    }

    private fun mapFromEntity(entity: MessageEntity): Map<String, Any?> {
        return mapOf(
            "packageName" to entity.packageName,
            "conversationTitle" to entity.conversationTitle,
            "sender" to entity.sender,
            "messageText" to entity.messageText,
            "messageType" to entity.messageType,
            "timestamp" to entity.timestamp,
            "isFromMe" to entity.isFromMe,
            "deviceId" to entity.deviceId,
            "dedupeKey" to entity.dedupeKey,
            "reactions" to entity.reactions,
            "replyToSender" to entity.replyToSender,
            "replyToText" to entity.replyToText
        )
    }

    private fun mapToEntity(map: Map<*, *>): MessageEntity {
        return MessageEntity(
            packageName = map["packageName"] as? String ?: "",
            conversationTitle = map["conversationTitle"] as? String,
            sender = map["sender"] as? String,
            messageText = map["messageText"] as? String,
            messageType = map["messageType"] as? String ?: "TEXT",
            timestamp = (map["timestamp"] as? Long) ?: System.currentTimeMillis(),
            isFromMe = map["isFromMe"] as? Boolean ?: false,
            deviceId = map["deviceId"] as? String,
            dedupeKey = map["dedupeKey"] as? String ?: "",
            reactions = map["reactions"] as? String,
            replyToSender = map["replyToSender"] as? String,
            replyToText = map["replyToText"] as? String,
            mediaPath = null, // Media sync would require Firebase Storage
            notificationKey = null,
            postTime = System.currentTimeMillis(),
            isReadMessage = false
        )
    }
}
