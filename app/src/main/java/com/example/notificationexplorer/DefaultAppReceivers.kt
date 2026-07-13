package com.example.notificationexplorer

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Required to be eligible as a default SMS app.
 * Action: android.provider.Telephony.SMS_DELIVER
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // No-op for now, we just need to exist to be the default
    }
}

/**
 * Required to be eligible as a default SMS app.
 * Action: android.provider.Telephony.WAP_PUSH_DELIVER
 */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // No-op
    }
}

/**
 * Required to be eligible as a default SMS app.
 * Action: android.intent.action.RESPOND_VIA_MESSAGE
 */
class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}

/**
 * Required to be eligible as a default SMS app.
 * Action: android.intent.action.SEND / SENDTO with sms/mms scheme
 */
class ComposeSmsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Just show a stub UI or route to MainActivity
        setContent {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Notification Explorer SMS")
            }
        }
    }
}
