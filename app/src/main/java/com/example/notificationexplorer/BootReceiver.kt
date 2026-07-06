package com.example.notificationexplorer

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.util.Log

/**
 * Nudges the system to reconnect our NotificationListenerService promptly
 * after a reboot, instead of waiting for Android's own (sometimes delayed)
 * reconnection. Note: this cannot recover anything sent+deleted while the
 * phone was actually off — only speeds up when we start listening again.
 *
 * Handles both BOOT_COMPLETED and LOCKED_BOOT_COMPLETED so the listener
 * starts as early as possible — even before the user unlocks the device
 * after a fresh reboot on devices with file-based encryption.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.LOCKED_BOOT_COMPLETED" -> {
                Log.i("BootReceiver", "Boot event received (${intent.action}), requesting NLS rebind")
                try {
                    val component = ComponentName(context, NotificationListener::class.java)
                    NotificationListenerService.requestRebind(component)
                } catch (e: Exception) {
                    Log.e("BootReceiver", "Failed to request rebind on boot", e)
                }
            }
        }
    }
}
