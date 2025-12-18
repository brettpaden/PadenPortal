package com.padentech.padenportal

import android.app.Application
import android.util.Log
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.padentech.padenportal.config.DeviceConfig
import com.padentech.padenportal.util.SoundManager
import com.padentech.padenportal.zoom.ZoomHelper

/**
 * Application class for Paden Portal
 * Handles app-wide initialization including Zoom SDK and sound system
 */
class PadenPortalApp : Application(), DefaultLifecycleObserver {
    
    companion object {
        private const val TAG = "PadenPortalApp"
        
        lateinit var instance: PadenPortalApp
            private set
    }
    
    lateinit var config: DeviceConfig
        private set
    
    override fun onCreate() {
        super<Application>.onCreate()
        instance = this
        
        Log.d(TAG, "Initializing Paden Portal App")
        
        // Load device configuration
        config = DeviceConfig.load(this)
        Log.d(TAG, "Config loaded - Meeting ID: ${config.zoom.meetingId}")
        
        // Initialize sound system
        SoundManager.initialize(this)
        
        // Observe app lifecycle for ambient sound management
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        
        // Initialize Zoom SDK (async)
        ZoomHelper.initialize(this) { success ->
            if (success) {
                Log.d(TAG, "Zoom SDK initialized successfully")
            } else {
                Log.e(TAG, "Failed to initialize Zoom SDK")
            }
        }
    }
    
    /**
     * Called when app comes to foreground
     */
    override fun onStart(owner: LifecycleOwner) {
        Log.d(TAG, "App coming to foreground - starting ambient sound")
        SoundManager.startAmbient()
    }
    
    /**
     * Called when app goes to background
     */
    override fun onStop(owner: LifecycleOwner) {
        Log.d(TAG, "App going to background - pausing ambient sound")
        SoundManager.pauseAmbient()
    }
    
    override fun onTerminate() {
        super.onTerminate()
        SoundManager.release()
    }
}

