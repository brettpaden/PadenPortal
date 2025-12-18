package com.padentech.padenportal.zoom

import android.content.Context
import android.util.Log
import com.padentech.padenportal.config.DeviceConfig
import us.zoom.sdk.*

/**
 * Helper class for Zoom Meeting SDK operations
 * Handles initialization, joining meetings, and call controls
 */
object ZoomHelper {
    
    private const val TAG = "ZoomHelper"
    
    private var isInitialized = false
    private var isInitializing = false
    private var initCallback: ((Boolean) -> Unit)? = null
    private val pendingCallbacks = mutableListOf<(Boolean) -> Unit>()
    private var initRetryCount = 0
    private const val MAX_INIT_RETRIES = 2
    private const val RETRY_DELAY_MS = 500L
    
    /**
     * Current meeting state
     */
    sealed class MeetingState {
        object Idle : MeetingState()
        object Connecting : MeetingState()
        object InMeeting : MeetingState()
        object Reconnecting : MeetingState()
        data class Error(val message: String) : MeetingState()
    }
    
    /**
     * Listener for meeting events
     */
    interface MeetingListener {
        fun onMeetingStateChanged(state: MeetingState)
        fun onAudioStatusChanged(isMuted: Boolean)
        fun onVideoStatusChanged(isVideoOn: Boolean)
    }
    
    private var meetingListener: MeetingListener? = null
    
    /**
     * Initialize the Zoom SDK
     * Must be called before any other Zoom operations
     * 
     * Note: For production, you need to generate a JWT token from your server
     * and pass it via jwtToken parameter
     */
    fun initialize(context: Context, callback: (Boolean) -> Unit) {
        Log.d(TAG, "initialize() called - isInitialized=$isInitialized, isInitializing=$isInitializing")
        
        if (isInitialized) {
            Log.d(TAG, "Already initialized, calling back immediately")
            callback(true)
            return
        }
        
        val sdk = ZoomSDK.getInstance()
        
        // Check if native SDK is already initialized (e.g., from previous session)
        if (sdk.isInitialized) {
            Log.d(TAG, "Native SDK already initialized, syncing local state")
            isInitialized = true
            isInitializing = false
            setupMeetingServiceListener()
            callback(true)
            return
        }
        
        // If already initializing, queue the callback
        if (isInitializing) {
            Log.d(TAG, "Already initializing, queuing callback")
            synchronized(pendingCallbacks) {
                pendingCallbacks.add(callback)
            }
            return
        }
        
        // Get JWT token from device config
        val config = DeviceConfig.load(context)
        val jwtTokenValue = config.zoom.jwtToken
        
        if (jwtTokenValue.isBlank() || jwtTokenValue == "PASTE_YOUR_JWT_TOKEN_HERE") {
            Log.e(TAG, "JWT token not configured! Edit device_config.json")
            callback(false)
            return
        }
        
        isInitializing = true
        initCallback = callback
        
        val params = ZoomSDKInitParams().apply {
            jwtToken = jwtTokenValue
            domain = "zoom.us"
            enableLog = true
            logSize = 5 // 5MB log size
        }
        
        val initListener = object : ZoomSDKInitializeListener {
            override fun onZoomSDKInitializeResult(errorCode: Int, internalErrorCode: Int) {
                Log.d(TAG, "Zoom SDK init result: errorCode=$errorCode, internalErrorCode=$internalErrorCode, retryCount=$initRetryCount")
                
                val success = (errorCode == ZoomError.ZOOM_ERROR_SUCCESS)
                
                // Check if we should retry on transient errors
                // Error 3 = ZOOM_ERROR_ILLEGAL_APP_KEY_OR_SECRET (can be transient network issue)
                if (!success && initRetryCount < MAX_INIT_RETRIES && errorCode == 3) {
                    initRetryCount++
                    Log.w(TAG, "SDK init failed with error $errorCode, retrying ($initRetryCount/$MAX_INIT_RETRIES) in ${RETRY_DELAY_MS}ms...")
                    isInitializing = false
                    
                    // Retry after a short delay
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        Log.d(TAG, "Retrying SDK initialization...")
                        initialize(context, initCallback ?: {})
                    }, RETRY_DELAY_MS)
                    return
                }
                
                isInitialized = success
                isInitializing = false
                
                if (isInitialized) {
                    Log.d(TAG, "Zoom SDK initialized successfully")
                    initRetryCount = 0  // Reset for future initializations
                    setupMeetingServiceListener()
                } else {
                    Log.e(TAG, "Zoom SDK initialization failed: $errorCode (internal: $internalErrorCode)")
                }
                
                // Notify primary callback
                initCallback?.invoke(isInitialized)
                initCallback = null
                
                // Notify all pending callbacks
                synchronized(pendingCallbacks) {
                    pendingCallbacks.forEach { it.invoke(isInitialized) }
                    pendingCallbacks.clear()
                }
            }

            override fun onZoomAuthIdentityExpired() {
                Log.w(TAG, "Zoom auth identity expired")
            }
        }
        
        Log.d(TAG, "Starting SDK initialization...")
        sdk.initialize(context, initListener, params)
    }
    
    /**
     * Check if SDK is ready
     */
    fun isReady(): Boolean {
        return isInitialized && ZoomSDK.getInstance().isInitialized
    }
    
    /**
     * Check if SDK is currently initializing
     */
    fun isCurrentlyInitializing(): Boolean {
        return isInitializing
    }
    
    /**
     * Get detailed initialization status for debugging
     */
    fun getInitStatusDetail(): String {
        val sdkInitialized = ZoomSDK.getInstance().isInitialized
        return "local=$isInitialized, sdk=$sdkInitialized, initializing=$isInitializing"
    }
    
    /**
     * Ensure SDK is initialized, waiting if necessary
     * Useful when user action requires SDK to be ready
     */
    fun ensureInitialized(context: Context, callback: (Boolean) -> Unit) {
        Log.d(TAG, "ensureInitialized() called")
        
        // Already ready
        if (isReady()) {
            Log.d(TAG, "SDK already ready")
            callback(true)
            return
        }
        
        // Trigger (re)initialization and wait for result
        initialize(context, callback)
    }
    
    /**
     * Set the meeting listener for UI updates
     */
    fun setMeetingListener(listener: MeetingListener?) {
        meetingListener = listener
    }
    
    /**
     * Setup meeting service listener for call events
     */
    private fun setupMeetingServiceListener() {
        val meetingService = ZoomSDK.getInstance().meetingService ?: return
        
        meetingService.addListener(object : MeetingServiceListener {
            override fun onMeetingStatusChanged(
                meetingStatus: MeetingStatus?,
                errorCode: Int,
                internalErrorCode: Int
            ) {
                Log.d(TAG, "Meeting status changed: $meetingStatus, error: $errorCode")
                
                val state = when (meetingStatus) {
                    MeetingStatus.MEETING_STATUS_CONNECTING -> MeetingState.Connecting
                    MeetingStatus.MEETING_STATUS_INMEETING -> MeetingState.InMeeting
                    MeetingStatus.MEETING_STATUS_RECONNECTING -> MeetingState.Reconnecting
                    MeetingStatus.MEETING_STATUS_IDLE -> MeetingState.Idle
                    MeetingStatus.MEETING_STATUS_FAILED -> {
                        val errorMsg = getMeetingErrorMessage(errorCode)
                        MeetingState.Error(errorMsg)
                    }
                    else -> MeetingState.Idle
                }
                
                meetingListener?.onMeetingStateChanged(state)
            }
            
            override fun onMeetingParameterNotification(param: MeetingParameter?) {}
        })
    }
    
    /**
     * Join a meeting anonymously with meeting number and password
     */
    fun joinMeeting(
        context: Context,
        meetingNumber: String,
        password: String,
        displayName: String,
        useCustomUI: Boolean = true
    ): Boolean {
        if (!isReady()) {
            Log.e(TAG, "SDK not initialized")
            return false
        }
        
        val meetingService = ZoomSDK.getInstance().meetingService
        if (meetingService == null) {
            Log.e(TAG, "Meeting service is null")
            return false
        }
        
        // Configure for custom UI if requested
        if (useCustomUI) {
            val settingsHelper = ZoomSDK.getInstance().meetingSettingsHelper
            settingsHelper?.isCustomizedMeetingUIEnabled = true
        }
        
        val joinParams = JoinMeetingParams().apply {
            this.meetingNo = meetingNumber
            this.password = password
            this.displayName = displayName
        }
        
        val joinOptions = JoinMeetingOptions().apply {
            no_driving_mode = true
            no_invite = true
            no_meeting_end_message = true
            no_titlebar = true
            no_bottom_toolbar = true
            no_dial_in_via_phone = true
            no_dial_out_to_phone = true
            no_disconnect_audio = true
            no_share = true
            no_audio = false
            no_video = false
        }
        
        val result = meetingService.joinMeetingWithParams(context, joinParams, joinOptions)
        Log.d(TAG, "Join meeting result: $result")
        
        return result == MeetingError.MEETING_ERROR_SUCCESS
    }
    
    /**
     * Join the configured default meeting
     */
    fun joinDefaultMeeting(context: Context): Boolean {
        val config = DeviceConfig.get()
        return joinMeeting(
            context = context,
            meetingNumber = config.zoom.meetingId,
            password = config.zoom.password,
            displayName = config.zoom.displayName
        )
    }
    
    /**
     * Leave the current meeting
     */
    fun leaveMeeting(endIfHost: Boolean = false) {
        val meetingService = ZoomSDK.getInstance().meetingService ?: return
        meetingService.leaveCurrentMeeting(endIfHost)
    }
    
    /**
     * Toggle audio mute state
     */
    fun toggleMute(): Boolean {
        val audioController = ZoomSDK.getInstance().inMeetingService?.inMeetingAudioController
            ?: return false
        
        val isMuted = audioController.isMyAudioMuted
        
        return if (isMuted) {
            audioController.muteMyAudio(false) // unmute
            meetingListener?.onAudioStatusChanged(false)
            true
        } else {
            audioController.muteMyAudio(true)
            meetingListener?.onAudioStatusChanged(true)
            true
        }
    }
    
    /**
     * Check if audio is muted
     */
    fun isAudioMuted(): Boolean {
        return ZoomSDK.getInstance().inMeetingService?.inMeetingAudioController?.isMyAudioMuted ?: true
    }
    
    /**
     * Toggle video on/off
     */
    fun toggleVideo(): Boolean {
        val videoController = ZoomSDK.getInstance().inMeetingService?.inMeetingVideoController
            ?: return false
        
        val isVideoOn = videoController.isMyVideoMuted.not()
        
        return if (isVideoOn) {
            videoController.muteMyVideo(true)
            meetingListener?.onVideoStatusChanged(false)
            true
        } else {
            videoController.muteMyVideo(false)
            meetingListener?.onVideoStatusChanged(true)
            true
        }
    }
    
    /**
     * Check if video is on
     */
    fun isVideoOn(): Boolean {
        return ZoomSDK.getInstance().inMeetingService?.inMeetingVideoController?.isMyVideoMuted?.not() ?: false
    }
    
    /**
     * Switch between front and back camera
     */
    fun switchCamera(): Boolean {
        val videoController = ZoomSDK.getInstance().inMeetingService?.inMeetingVideoController
            ?: return false
        
        return videoController.switchToNextCamera()
    }
    
    /**
     * Get the video view for rendering
     */
    fun getVideoView(context: Context): MobileRTCVideoView? {
        return MobileRTCVideoView(context)
    }
    
    /**
     * Check if currently in a meeting
     */
    fun isInMeeting(): Boolean {
        val status = ZoomSDK.getInstance().meetingService?.meetingStatus
        return status == MeetingStatus.MEETING_STATUS_INMEETING
    }
    
    /**
     * Get error message for meeting error codes
     */
    private fun getMeetingErrorMessage(errorCode: Int): String {
        return when (errorCode) {
            MeetingError.MEETING_ERROR_INVALID_ARGUMENTS -> "Invalid meeting parameters"
            MeetingError.MEETING_ERROR_NETWORK_UNAVAILABLE -> "Network unavailable"
            MeetingError.MEETING_ERROR_INCORRECT_MEETING_NUMBER -> "Invalid meeting number"
            MeetingError.MEETING_ERROR_MEETING_NOT_EXIST -> "Meeting does not exist"
            MeetingError.MEETING_ERROR_TIMEOUT -> "Connection timeout"
            MeetingError.MEETING_ERROR_WEB_SERVICE_FAILED -> "Web service failed"
            else -> "Meeting error: $errorCode"
        }
    }
}
