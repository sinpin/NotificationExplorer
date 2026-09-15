package com.sinpin.notificationexplorer

import android.app.Application
import android.util.Log
import com.sinpin.notificationexplorer.db.AppDatabase
import com.sinpin.notificationexplorer.settings.SettingsManager
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.ktx.auth
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.nio.charset.Charset

class NotificationExplorerApp : Application() {
    
    var firebaseSyncManager: FirebaseSyncManager? = null
        private set

    override fun onCreate() {
        super.onCreate()

        // Always ensure defaults are seeded (handles users who already passed first-launch)
        SettingsManager.ensureDefaultKeywords(this)

        // Load default settings on first launch
        if (SettingsManager.isFirstLaunch(this)) {
            try {
                val inputStream = assets.open("default_settings.json")
                val size = inputStream.available()
                val buffer = ByteArray(size)
                inputStream.read(buffer)
                inputStream.close()
                
                val jsonString = String(buffer, Charset.forName("UTF-8"))
                val jsonObject = JSONObject(jsonString)
                
                val keywordsArray = jsonObject.getJSONArray("keywords")
                val keywordsSet = mutableSetOf<String>()
                for (i in 0 until keywordsArray.length()) {
                    keywordsSet.add(keywordsArray.getString(i))
                }
                SettingsManager.setImportantKeywords(this, keywordsSet)
                
                if (jsonObject.has("importantBgColor")) {
                    SettingsManager.setImportantBgColor(this, jsonObject.getString("importantBgColor"))
                }
                
                SettingsManager.setFirstLaunchComplete(this)
            } catch (e: Exception) {
                Log.e("NotificationExplorerApp", "Error reading default_settings.json", e)
            }
        }
        
        val db = AppDatabase.getInstance(this)

        // Run dynamic keyword cleanup on startup (background thread)
        GlobalScope.launch(Dispatchers.IO) {
            try {
                AppDatabase.runKeywordCleanup(applicationContext)
                Log.d("NotificationExplorerApp", "Keyword cleanup completed")
            } catch (e: Exception) {
                Log.e("NotificationExplorerApp", "Keyword cleanup failed", e)
            }
        }
        
        try {
            FirebaseApp.initializeApp(this)
            firebaseSyncManager = FirebaseSyncManager(this, db.messageDao())
            
            // Basic anonymous auth for sync if not already signed in
            if (Firebase.auth.currentUser == null) {
                Firebase.auth.signInAnonymously().addOnSuccessListener {
                    firebaseSyncManager?.startSync()
                }
            } else {
                firebaseSyncManager?.startSync()
            }
        } catch (e: Exception) {
            Log.e("NotificationExplorerApp", "Firebase initialization failed. Sync disabled.", e)
        }
    }
}
