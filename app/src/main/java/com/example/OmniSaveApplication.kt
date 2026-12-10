package com.example

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp

class OmniSaveApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }.onFailure { err ->
            Log.w("OmniSaveApplication", "Firebase initialization deferred or unavailable: ${err.message}")
        }
    }
}
