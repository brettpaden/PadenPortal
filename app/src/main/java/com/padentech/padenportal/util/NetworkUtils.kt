package com.padentech.padenportal.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log

/**
 * Utility functions for network connectivity
 */
object NetworkUtils {
    
    private const val TAG = "NetworkUtils"
    
    // Request code for ACTION_WIFI_ADD_NETWORKS
    const val REQUEST_CODE_WIFI_ADD = 1001
    
    /**
     * Check if the device is connected to the internet
     */
    fun isConnectedToInternet(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
               capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
    
    /**
     * Check if the device is connected to Wi-Fi
     */
    fun isConnectedToWifi(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
    
    /**
     * Get the current Wi-Fi SSID (if connected)
     * Note: Requires location permission on Android 10+
     */
    @Suppress("DEPRECATION")
    fun getCurrentWifiSsid(context: Context): String? {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val wifiInfo = wifiManager.connectionInfo
        
        return wifiInfo?.ssid?.let { ssid ->
            // Remove quotes from SSID
            if (ssid.startsWith("\"") && ssid.endsWith("\"")) {
                ssid.substring(1, ssid.length - 1)
            } else {
                ssid
            }
        }?.takeIf { it != "<unknown ssid>" }
    }
    
    /**
     * Connect to a Wi-Fi network using credentials from a QR code.
     * 
     * - Android 11+: Uses ACTION_WIFI_ADD_NETWORKS to add as a saved network
     * - Android 10: Uses WifiNetworkSuggestion API  
     * - Android 9 and below: Uses legacy WifiConfiguration
     * 
     * @param activity The activity context (needed for startActivityForResult on Android 11+)
     * @param credentials The Wi-Fi credentials from QR code
     * @param onNeedsActivityResult Called when we need to wait for activity result (Android 11+)
     * @param onSuccess Callback when connection is established (Android 10 and below)
     * @param onFailure Callback when connection fails with error message
     */
    fun connectToWifi(
        activity: Activity,
        credentials: WifiCredentials,
        onNeedsActivityResult: () -> Unit,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        Log.d(TAG, "Attempting to connect to WiFi: ${credentials.ssid}")
        
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                // Android 11+ - use ACTION_WIFI_ADD_NETWORKS for proper network saving
                connectToWifiAndroid11Plus(activity, credentials, onNeedsActivityResult, onFailure)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                // Android 10 - use WifiNetworkSuggestion
                connectToWifiAndroid10(activity, credentials, onSuccess, onFailure)
            }
            else -> {
                // Android 9 and below - use legacy WifiConfiguration
                connectToWifiLegacy(activity, credentials, onSuccess, onFailure)
            }
        }
    }
    
    /**
     * Android 11+ (API 30+) - Use ACTION_WIFI_ADD_NETWORKS intent
     * This properly adds the network as a saved network that the system manages
     */
    @Suppress("DEPRECATION")
    private fun connectToWifiAndroid11Plus(
        activity: Activity,
        credentials: WifiCredentials,
        onNeedsActivityResult: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onFailure("Android 11+ required for this method")
            return
        }
        
        try {
            val suggestion = buildWifiNetworkSuggestion(credentials)
            if (suggestion == null) {
                onFailure("Failed to build network configuration")
                return
            }
            
            val bundle = Bundle()
            bundle.putParcelableArrayList(
                Settings.EXTRA_WIFI_NETWORK_LIST,
                arrayListOf(suggestion)
            )
            
            val intent = Intent(Settings.ACTION_WIFI_ADD_NETWORKS)
            intent.putExtras(bundle)
            
            Log.d(TAG, "Launching ACTION_WIFI_ADD_NETWORKS for: ${credentials.ssid}")
            Log.d(TAG, "  Security type: ${credentials.securityType}")
            Log.d(TAG, "  Password length: ${credentials.password.length}")
            
            // Signal that we're waiting for result BEFORE launching
            onNeedsActivityResult()
            
            activity.startActivityForResult(intent, REQUEST_CODE_WIFI_ADD)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch WiFi add networks", e)
            onFailure("Failed to add network: ${e.message}")
        }
    }
    
    /**
     * Android 10 (API 29) - Use WifiNetworkSuggestion API
     * This adds the network as a suggestion that the system will auto-connect to
     */
    private fun connectToWifiAndroid10(
        context: Context,
        credentials: WifiCredentials,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            onFailure("Android 10+ required")
            return
        }
        
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        
        val suggestion = buildWifiNetworkSuggestion(credentials)
        if (suggestion == null) {
            onFailure("Failed to build network configuration")
            return
        }
        
        // Remove any existing suggestions for this SSID first
        val existingSuggestions = listOf(suggestion)
        wifiManager.removeNetworkSuggestions(existingSuggestions)
        
        // Add the new suggestion
        val status = wifiManager.addNetworkSuggestions(listOf(suggestion))
        
        when (status) {
            WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS -> {
                Log.d(TAG, "Network suggestion added successfully for: ${credentials.ssid}")
                
                // The network is now suggested. System will connect automatically.
                // Give it a moment to connect
                Handler(Looper.getMainLooper()).postDelayed({
                    if (isConnectedToWifi(context)) {
                        val currentSsid = getCurrentWifiSsid(context)
                        if (currentSsid == credentials.ssid) {
                            onSuccess()
                        } else {
                            // Connected to WiFi but not the right network yet
                            // This can happen, suggest user wait or toggle WiFi
                            onSuccess() // Still report success - network is added
                        }
                    } else {
                        // Network suggestion added, but not connected yet
                        // This is normal - system will auto-connect when ready
                        onSuccess()
                    }
                }, 3000)
            }
            WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE -> {
                Log.d(TAG, "Network already suggested: ${credentials.ssid}")
                onSuccess() // Already added is fine
            }
            WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_APP_DISALLOWED -> {
                Log.e(TAG, "App not allowed to add network suggestions")
                onFailure("App permission denied. Please enable WiFi control permission in settings.")
            }
            else -> {
                Log.e(TAG, "Failed to add network suggestion, status: $status")
                onFailure("Failed to add network (error $status)")
            }
        }
    }
    
    /**
     * Build a WifiNetworkSuggestion from credentials
     */
    private fun buildWifiNetworkSuggestion(credentials: WifiCredentials): WifiNetworkSuggestion? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null
        }
        
        val builder = WifiNetworkSuggestion.Builder()
            .setSsid(credentials.ssid)
        
        when (credentials.securityType) {
            WifiCredentials.SecurityType.WPA,
            WifiCredentials.SecurityType.WPA2 -> {
                builder.setWpa2Passphrase(credentials.password)
            }
            WifiCredentials.SecurityType.WPA3 -> {
                builder.setWpa3Passphrase(credentials.password)
            }
            WifiCredentials.SecurityType.OPEN -> {
                // No password needed
            }
            WifiCredentials.SecurityType.WEP -> {
                // WEP is not supported on Android 10+
                Log.w(TAG, "WEP not supported on Android 10+")
                return null
            }
        }
        
        if (credentials.isHidden) {
            builder.setIsHiddenSsid(true)
        }
        
        return builder.build()
    }
    
    /**
     * Legacy Wi-Fi connection for Android 9 and below
     */
    @Suppress("DEPRECATION")
    private fun connectToWifiLegacy(
        context: Context,
        credentials: WifiCredentials,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        
        // Ensure WiFi is enabled
        if (!wifiManager.isWifiEnabled) {
            wifiManager.isWifiEnabled = true
        }
        
        val wifiConfig = WifiConfiguration().apply {
            SSID = "\"${credentials.ssid}\""
            
            when (credentials.securityType) {
                WifiCredentials.SecurityType.WPA,
                WifiCredentials.SecurityType.WPA2,
                WifiCredentials.SecurityType.WPA3 -> {
                    preSharedKey = "\"${credentials.password}\""
                    allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                }
                WifiCredentials.SecurityType.WEP -> {
                    wepKeys[0] = "\"${credentials.password}\""
                    wepTxKeyIndex = 0
                    allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
                    allowedGroupCiphers.set(WifiConfiguration.GroupCipher.WEP40)
                }
                WifiCredentials.SecurityType.OPEN -> {
                    allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
                }
            }
            
            if (credentials.isHidden) {
                hiddenSSID = true
            }
        }
        
        try {
            // Remove any existing configuration for this network
            val existingConfigs = wifiManager.configuredNetworks
            existingConfigs?.find { it.SSID == "\"${credentials.ssid}\"" }?.let { existing ->
                wifiManager.removeNetwork(existing.networkId)
            }
            
            // Add and enable the new network
            val networkId = wifiManager.addNetwork(wifiConfig)
            if (networkId == -1) {
                onFailure("Failed to add network configuration")
                return
            }
            
            wifiManager.disconnect()
            val enabled = wifiManager.enableNetwork(networkId, true)
            val reconnected = wifiManager.reconnect()
            
            if (enabled && reconnected) {
                Log.d(TAG, "WiFi connection initiated for: ${credentials.ssid}")
                // Give it a moment to connect, then check status
                Handler(Looper.getMainLooper()).postDelayed({
                    if (isConnectedToWifi(context)) {
                        onSuccess()
                    } else {
                        onFailure("Connection attempt completed, but not connected. Please verify the password.")
                    }
                }, 3000)
            } else {
                onFailure("Failed to enable network")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to connect to WiFi", e)
            onFailure("Failed to connect: ${e.message}")
        }
    }
    
    /**
     * Handle the result from ACTION_WIFI_ADD_NETWORKS (Android 11+)
     * Call this from your Activity's onActivityResult
     * 
     * @return true if this was handled, false if requestCode didn't match
     */
    fun handleWifiAddResult(
        requestCode: Int,
        resultCode: Int,
        data: android.content.Intent?,
        context: Context,
        expectedSsid: String?,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ): Boolean {
        if (requestCode != REQUEST_CODE_WIFI_ADD) {
            Log.d(TAG, "handleWifiAddResult: not our request code ($requestCode vs $REQUEST_CODE_WIFI_ADD)")
            return false
        }
        
        Log.d(TAG, "handleWifiAddResult: resultCode=$resultCode, expectedSsid=$expectedSsid")
        
        // Check the result data for more details (Android 11+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && data != null) {
            val resultList = data.getIntegerArrayListExtra(Settings.EXTRA_WIFI_NETWORK_RESULT_LIST)
            Log.d(TAG, "handleWifiAddResult: resultList=$resultList")
            
            if (resultList != null && resultList.isNotEmpty()) {
                val firstResult = resultList[0]
                when (firstResult) {
                    Settings.ADD_WIFI_RESULT_SUCCESS -> {
                        Log.d(TAG, "Network added successfully (ADD_WIFI_RESULT_SUCCESS)")
                        // Give system a moment to connect, then verify
                        Handler(Looper.getMainLooper()).postDelayed({
                            verifyAndConnect(context, expectedSsid, onSuccess, onFailure)
                        }, 1500)
                        return true
                    }
                    Settings.ADD_WIFI_RESULT_ADD_OR_UPDATE_FAILED -> {
                        Log.e(TAG, "Network add failed (ADD_OR_UPDATE_FAILED)")
                        onFailure("Failed to save network. Please try adding manually in Settings.")
                        return true
                    }
                    Settings.ADD_WIFI_RESULT_ALREADY_EXISTS -> {
                        Log.d(TAG, "Network already exists (ALREADY_EXISTS)")
                        // Network exists, try to connect to it
                        verifyAndConnect(context, expectedSsid, onSuccess, onFailure)
                        return true
                    }
                    else -> {
                        Log.w(TAG, "Unknown result code: $firstResult")
                    }
                }
            }
        }
        
        // Fallback to checking resultCode
        if (resultCode == Activity.RESULT_OK) {
            Log.d(TAG, "WiFi dialog returned OK, verifying connection...")
            Handler(Looper.getMainLooper()).postDelayed({
                verifyAndConnect(context, expectedSsid, onSuccess, onFailure)
            }, 1500)
        } else if (resultCode == Activity.RESULT_CANCELED) {
            Log.d(TAG, "User cancelled the WiFi add dialog")
            onFailure("Cancelled. Please try again or add the network manually.")
        } else {
            Log.e(TAG, "WiFi network add failed, resultCode: $resultCode")
            onFailure("Network was not added (code: $resultCode). Please try manually.")
        }
        
        return true
    }
    
    /**
     * Verify connection after adding network, and trigger WiFi reconnect if needed
     */
    private fun verifyAndConnect(
        context: Context,
        expectedSsid: String?,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        val currentSsid = getCurrentWifiSsid(context)
        Log.d(TAG, "verifyAndConnect: currentSsid=$currentSsid, expectedSsid=$expectedSsid")
        
        if (currentSsid == expectedSsid) {
            Log.d(TAG, "Already connected to $expectedSsid!")
            onSuccess()
            return
        }
        
        // Network was saved but we're not connected yet
        // Try to trigger a reconnect by toggling WiFi or just report success
        // since the network IS saved and will auto-connect
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        
        if (wifiManager.isWifiEnabled) {
            Log.d(TAG, "Network saved. WiFi is enabled, should auto-connect soon.")
            // The network is saved - report success
            // Android should auto-connect when it sees the network
            onSuccess()
        } else {
            Log.d(TAG, "WiFi is disabled, enabling...")
            // Note: On Android 10+ this may not work and requires user action
            onFailure("Network saved, but WiFi is disabled. Please enable WiFi.")
        }
    }
    
    /**
     * Create an intent to open the system Wi-Fi settings panel
     * This is the modern approach that works well on Android 10+
     */
    fun createWifiSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Use the Internet connectivity panel (Android 10+)
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            // Fallback to Wi-Fi settings
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
    }
    
    /**
     * Create an intent to open Wi-Fi settings for connecting to a specific network
     * After scanning a QR code, we open the system panel so user can confirm connection
     */
    fun createWifiConnectIntent(ssid: String? = null): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ - use the Internet connectivity panel
            // The user will see available networks and can select the one from QR
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }
    }
    
    /**
     * Get connection status text for display
     */
    fun getConnectionStatusText(context: Context): String {
        return when {
            isConnectedToWifi(context) -> {
                val ssid = getCurrentWifiSsid(context)
                if (ssid != null) "Connected to $ssid" else "Connected to Wi-Fi"
            }
            isConnectedToInternet(context) -> "Connected (Mobile Data)"
            else -> "Not connected"
        }
    }
    
    /**
     * Check if we have a usable network connection for Zoom
     */
    fun hasUsableConnection(context: Context): Boolean {
        return isConnectedToInternet(context)
    }
}

