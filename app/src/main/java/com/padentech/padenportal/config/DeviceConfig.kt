package com.padentech.padenportal.config

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.padentech.padenportal.BuildConfig
import java.io.InputStreamReader

/**
 * Device configuration loaded from assets/device_config.json
 * Falls back to BuildConfig values if config file is missing or invalid.
 */
data class DeviceConfig(
    @SerializedName("zoom")
    val zoom: ZoomConfig = ZoomConfig(),
    
    @SerializedName("app")
    val app: AppConfig = AppConfig()
) {
    data class ZoomConfig(
        @SerializedName("jwt_token")
        val jwtToken: String = "",
        
        @SerializedName("meeting_id")
        val meetingId: String = BuildConfig.ZOOM_MEETING_ID,
        
        @SerializedName("password")
        val password: String = BuildConfig.ZOOM_MEETING_PASSWORD,
        
        @SerializedName("display_name")
        val displayName: String = BuildConfig.ZOOM_DISPLAY_NAME
    )
    
    data class AppConfig(
        @SerializedName("device_name")
        val deviceName: String = "Paden Portal",
        
        @SerializedName("auto_join_on_ready")
        val autoJoinOnReady: Boolean = false
    )
    
    companion object {
        private const val CONFIG_FILE = "device_config.json"
        private var instance: DeviceConfig? = null
        
        /**
         * Load configuration from assets/device_config.json
         * Returns default config if file is missing or invalid.
         */
        fun load(context: Context): DeviceConfig {
            if (instance != null) return instance!!
            
            instance = try {
                context.assets.open(CONFIG_FILE).use { stream ->
                    InputStreamReader(stream).use { reader ->
                        Gson().fromJson(reader, DeviceConfig::class.java)
                    }
                }
            } catch (e: Exception) {
                // Fallback to defaults from BuildConfig
                DeviceConfig()
            }
            
            return instance!!
        }
        
        /**
         * Get cached instance or default config
         */
        fun get(): DeviceConfig = instance ?: DeviceConfig()
    }
}

