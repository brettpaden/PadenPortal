package com.padentech.padenportal.util

/**
 * Parser for Wi-Fi QR code format:
 * WIFI:S:<SSID>;T:<WEP|WPA|blank>;P:<PASSWORD>;H:<true|false|blank>;;
 */
data class WifiCredentials(
    val ssid: String,
    val password: String,
    val securityType: SecurityType,
    val isHidden: Boolean
) {
    enum class SecurityType {
        OPEN,
        WEP,
        WPA,
        WPA2,
        WPA3
    }
}

object WifiQrParser {
    
    private val WIFI_QR_PATTERN = Regex(
        """WIFI:(?:S:(?<ssid>[^;]*);)?(?:T:(?<type>[^;]*);)?(?:P:(?<password>[^;]*);)?(?:H:(?<hidden>[^;]*);)?;?""",
        RegexOption.IGNORE_CASE
    )
    
    /**
     * Parse a Wi-Fi QR code string into WifiCredentials
     * Returns null if the string is not a valid Wi-Fi QR format
     */
    fun parse(qrContent: String): WifiCredentials? {
        if (!qrContent.startsWith("WIFI:", ignoreCase = true)) {
            return null
        }
        
        return try {
            val parts = parseWifiString(qrContent)
            
            val ssid = parts["S"] ?: return null
            if (ssid.isBlank()) return null
            
            val password = parts["P"] ?: ""
            val securityType = parseSecurityType(parts["T"] ?: "")
            val isHidden = parts["H"]?.equals("true", ignoreCase = true) ?: false
            
            WifiCredentials(
                ssid = unescapeWifiString(ssid),
                password = unescapeWifiString(password),
                securityType = securityType,
                isHidden = isHidden
            )
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Parse the Wi-Fi QR string into key-value pairs
     */
    private fun parseWifiString(content: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        
        // Remove "WIFI:" prefix and trailing ";;"
        var data = content.removePrefix("WIFI:").removeSuffix(";;").removeSuffix(";")
        
        // Parse each field
        val fields = mutableListOf<String>()
        var currentField = StringBuilder()
        var escaped = false
        
        for (char in data) {
            when {
                escaped -> {
                    currentField.append(char)
                    escaped = false
                }
                char == '\\' -> escaped = true
                char == ';' -> {
                    fields.add(currentField.toString())
                    currentField = StringBuilder()
                }
                else -> currentField.append(char)
            }
        }
        if (currentField.isNotEmpty()) {
            fields.add(currentField.toString())
        }
        
        // Parse each field as key:value
        for (field in fields) {
            val colonIndex = field.indexOf(':')
            if (colonIndex > 0) {
                val key = field.substring(0, colonIndex)
                val value = field.substring(colonIndex + 1)
                result[key] = value
            }
        }
        
        return result
    }
    
    /**
     * Unescape special characters in Wi-Fi QR strings
     */
    private fun unescapeWifiString(value: String): String {
        return value
            .replace("\\;", ";")
            .replace("\\:", ":")
            .replace("\\\\", "\\")
            .replace("\\,", ",")
    }
    
    /**
     * Parse security type from the T field
     */
    private fun parseSecurityType(type: String): WifiCredentials.SecurityType {
        return when (type.uppercase()) {
            "WPA", "WPA2", "WPA/WPA2" -> WifiCredentials.SecurityType.WPA2
            "WPA3", "SAE" -> WifiCredentials.SecurityType.WPA3
            "WEP" -> WifiCredentials.SecurityType.WEP
            "NOPASS", "", "NONE" -> WifiCredentials.SecurityType.OPEN
            else -> WifiCredentials.SecurityType.WPA2 // Default to WPA2
        }
    }
    
    /**
     * Check if a string looks like a Wi-Fi QR code
     */
    fun isWifiQr(content: String): Boolean {
        return content.startsWith("WIFI:", ignoreCase = true)
    }
}

