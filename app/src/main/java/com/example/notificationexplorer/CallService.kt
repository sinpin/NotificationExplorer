package com.example.notificationexplorer

import android.content.Intent
import android.os.IBinder
import android.telecom.Call
import android.telecom.InCallService

/**
 * Required to be eligible as a default Dialer app.
 * Action: android.telecom.InCallService
 */
class CallService : InCallService() {
    
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        // Just let it exist. We don't actually handle the UI for the call yet,
        // but we need this service to be a default dialer.
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
    }
}
