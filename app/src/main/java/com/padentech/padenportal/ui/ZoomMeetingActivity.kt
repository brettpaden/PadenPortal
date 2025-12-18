package com.padentech.padenportal.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.snackbar.Snackbar
import com.padentech.padenportal.R
import com.padentech.padenportal.databinding.ActivityZoomMeetingBinding
import com.padentech.padenportal.util.SoundManager
import com.padentech.padenportal.util.SoundManager.addClickSound
import com.padentech.padenportal.zoom.ZoomHelper
import us.zoom.sdk.*

/**
 * Zoom Meeting Activity - Custom UI for video calls
 * Features:
 * - Mute, Camera, Flip Camera, Preview, End Call controls
 * - Draggable self-view picture-in-picture window
 * - Auto-hide controls after 10 seconds
 * - Screen stays on at full brightness
 */
class ZoomMeetingActivity : AppCompatActivity(), ZoomHelper.MeetingListener {

    private lateinit var binding: ActivityZoomMeetingBinding
    
    private var isMuted = false
    private var isVideoOn = true
    private var meetingJoined = false
    private var isBackCamera = false
    private var selfViewVisible = false
    
    // Auto-hide controls
    private val handler = Handler(Looper.getMainLooper())
    private var controlsVisible = true
    private val hideControlsRunnable = Runnable { hideControls() }
    private val autoHideDelay = 10000L // 10 seconds
    
    // Draggable self-view tracking
    private var selfViewDragStartX = 0f
    private var selfViewDragStartY = 0f
    private var selfViewInitialX = 0f
    private var selfViewInitialY = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        binding = ActivityZoomMeetingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        // Stop ambient sound during Zoom calls
        SoundManager.stopAmbient()
        
        // Keep screen on and at full brightness during the call
        keepScreenOn()
        
        hideSystemUI()
        setupControls()
        setupTouchListener()
        setupDraggableSelfView()
        
        // Set up meeting listener
        ZoomHelper.setMeetingListener(this)
        
        // Join the meeting
        joinMeeting()
    }
    
    /**
     * Keep the screen on and at full brightness during video calls
     */
    private fun keepScreenOn() {
        // Keep screen on
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        
        // Set brightness to maximum (1.0f = 100%)
        val layoutParams = window.attributes
        layoutParams.screenBrightness = 1.0f
        window.attributes = layoutParams
    }
    
    private fun hideSystemUI() {
        window.insetsController?.let { controller ->
            controller.hide(WindowInsets.Type.systemBars())
            controller.systemBarsBehavior = 
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
    
    private fun setupControls() {
        // Add click sounds to all buttons
        binding.btnMute.addClickSound()
        binding.btnCamera.addClickSound()
        binding.btnFlipCamera.addClickSound()
        binding.btnPreview.addClickSound()
        binding.btnEndCall.addClickSound()
        binding.btnDismissSelfView.addClickSound()
        
        binding.btnMute.setOnClickListener {
            resetAutoHideTimer()
            toggleMute()
        }
        
        binding.btnCamera.setOnClickListener {
            resetAutoHideTimer()
            toggleCamera()
        }
        
        binding.btnFlipCamera.setOnClickListener {
            resetAutoHideTimer()
            flipCamera()
        }
        
        binding.btnPreview.setOnClickListener {
            resetAutoHideTimer()
            toggleSelfView()
        }
        
        binding.btnEndCall.setOnClickListener {
            resetAutoHideTimer()
            endCall()
        }
        
        binding.btnDismissSelfView.setOnClickListener {
            hideSelfView()
        }
    }
    
    /**
     * Set up touch listener to show/hide controls
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchListener() {
        binding.rootLayout.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN && meetingJoined) {
                if (controlsVisible) {
                    // Reset the auto-hide timer
                    resetAutoHideTimer()
                } else {
                    // Show controls
                    showControls()
                }
            }
            false
        }
    }
    
    /**
     * Set up draggable self-view window
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupDraggableSelfView() {
        binding.selfViewCard.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    // Record starting positions
                    selfViewDragStartX = event.rawX
                    selfViewDragStartY = event.rawY
                    selfViewInitialX = view.translationX
                    selfViewInitialY = view.translationY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    // Calculate new position
                    val deltaX = event.rawX - selfViewDragStartX
                    val deltaY = event.rawY - selfViewDragStartY
                    
                    var newX = selfViewInitialX + deltaX
                    var newY = selfViewInitialY + deltaY
                    
                    // Constrain to screen bounds
                    val parent = binding.rootLayout
                    val maxX = (parent.width - view.width - 16).toFloat()
                    val minX = -(view.left - 16).toFloat()
                    val maxY = (parent.height - view.height - 16).toFloat()
                    val minY = -(view.top - 16).toFloat()
                    
                    newX = newX.coerceIn(minX, maxX)
                    newY = newY.coerceIn(minY, maxY)
                    
                    view.translationX = newX
                    view.translationY = newY
                    true
                }
                MotionEvent.ACTION_UP -> {
                    // Check if this was a click (minimal movement)
                    val deltaX = kotlin.math.abs(event.rawX - selfViewDragStartX)
                    val deltaY = kotlin.math.abs(event.rawY - selfViewDragStartY)
                    if (deltaX < 10 && deltaY < 10) {
                        // This was a tap, not a drag - let children handle it
                        false
                    } else {
                        true
                    }
                }
                else -> false
            }
        }
    }
    
    /**
     * Show controls with animation
     */
    private fun showControls() {
        if (controlsVisible) return
        controlsVisible = true
        
        binding.controlBar.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(300)
            .setInterpolator(DecelerateInterpolator())
            .withStartAction {
                binding.controlBar.visibility = View.VISIBLE
            }
            .start()
        
        binding.textStatus.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(300)
            .setInterpolator(DecelerateInterpolator())
            .withStartAction {
                binding.textStatus.visibility = View.VISIBLE
            }
            .start()
        
        // Start auto-hide timer
        resetAutoHideTimer()
    }
    
    /**
     * Hide controls with animation
     */
    private fun hideControls() {
        if (!controlsVisible) return
        controlsVisible = false
        
        binding.controlBar.animate()
            .alpha(0f)
            .translationY(100f)
            .setDuration(300)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction {
                binding.controlBar.visibility = View.INVISIBLE
            }
            .start()
        
        binding.textStatus.animate()
            .alpha(0f)
            .translationY(-50f)
            .setDuration(300)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction {
                binding.textStatus.visibility = View.INVISIBLE
            }
            .start()
    }
    
    /**
     * Reset the auto-hide timer
     */
    private fun resetAutoHideTimer() {
        handler.removeCallbacks(hideControlsRunnable)
        handler.postDelayed(hideControlsRunnable, autoHideDelay)
    }
    
    /**
     * Stop the auto-hide timer
     */
    private fun stopAutoHideTimer() {
        handler.removeCallbacks(hideControlsRunnable)
    }
    
    private fun joinMeeting() {
        showConnecting()
        
        val success = ZoomHelper.joinDefaultMeeting(this)
        
        if (!success) {
            Log.e(TAG, "Failed to start joining meeting")
            showError(getString(R.string.error_zoom_join))
            finish()
        }
    }
    
    private fun showConnecting() {
        binding.connectingOverlay.visibility = View.VISIBLE
        binding.controlBar.visibility = View.GONE
        binding.textStatus.visibility = View.GONE
        binding.selfViewCard.visibility = View.GONE
    }
    
    private fun showInMeeting() {
        binding.connectingOverlay.visibility = View.GONE
        binding.controlBar.visibility = View.VISIBLE
        binding.textStatus.visibility = View.VISIBLE
        
        // Update button states
        updateMuteButton()
        updateCameraButton()
        updateFlipCameraButton()
        updatePreviewButton()
        
        // Setup video rendering
        setupVideoView()
        
        // Show self-view by default
        showSelfView()
        
        // Start auto-hide timer
        resetAutoHideTimer()
    }
    
    private fun setupVideoView() {
        // For custom UI, we need to use the MobileRTCVideoView
        try {
            val videoView = MobileRTCVideoView(this)
            binding.videoContainer.removeAllViews()
            binding.videoContainer.addView(videoView)
            
            // Get the video view manager and add active speaker video
            val videoViewManager = videoView.videoViewManager
            if (videoViewManager != null) {
                // Create render info for the active video (full screen: 0,0 to 100,100)
                val renderInfo = MobileRTCVideoUnitRenderInfo(0, 0, 100, 100)
                // Add active speaker video unit
                videoViewManager.addActiveVideoUnit(renderInfo)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error setting up video view", e)
        }
    }
    
    /**
     * Toggle self-view visibility
     */
    private fun toggleSelfView() {
        if (selfViewVisible) {
            hideSelfView()
        } else {
            showSelfView()
        }
    }
    
    /**
     * Show the self-view picture-in-picture window
     */
    private fun showSelfView() {
        if (selfViewVisible) return
        selfViewVisible = true
        updatePreviewButton()
        
        binding.selfViewCard.visibility = View.VISIBLE
        
        // Animate in
        binding.selfViewCard.alpha = 0f
        binding.selfViewCard.scaleX = 0.8f
        binding.selfViewCard.scaleY = 0.8f
        binding.selfViewCard.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(300)
            .setInterpolator(DecelerateInterpolator())
            .start()
        
        // Setup self video view
        setupSelfVideoView()
    }
    
    /**
     * Hide the self-view window
     */
    private fun hideSelfView() {
        if (!selfViewVisible) return
        selfViewVisible = false
        updatePreviewButton()
        
        binding.selfViewCard.animate()
            .alpha(0f)
            .scaleX(0.8f)
            .scaleY(0.8f)
            .setDuration(200)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction {
                binding.selfViewCard.visibility = View.GONE
            }
            .start()
    }
    
    /**
     * Setup the self video view (local camera preview)
     */
    private fun setupSelfVideoView() {
        try {
            val selfVideoView = MobileRTCVideoView(this)
            binding.selfViewContainer.removeAllViews()
            binding.selfViewContainer.addView(selfVideoView)
            
            // Apply clipping for rounded corners
            binding.selfViewContainer.clipToOutline = true
            
            val videoViewManager = selfVideoView.videoViewManager
            if (videoViewManager != null) {
                val inMeetingService = ZoomSDK.getInstance().inMeetingService
                val myUserId = inMeetingService?.myUserID ?: return
                
                // Create render info for self video
                val renderInfo = MobileRTCVideoUnitRenderInfo(0, 0, 100, 100)
                videoViewManager.addAttendeeVideoUnit(myUserId, renderInfo)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error setting up self video view", e)
        }
    }
    
    private fun toggleMute() {
        val success = ZoomHelper.toggleMute()
        if (success) {
            isMuted = ZoomHelper.isAudioMuted()
            updateMuteButton()
        }
    }
    
    private fun updateMuteButton() {
        isMuted = ZoomHelper.isAudioMuted()
        
        if (isMuted) {
            binding.btnMute.setIconResource(R.drawable.ic_mic_off)
            binding.btnMute.setBackgroundColor(getColor(R.color.mute_active))
        } else {
            binding.btnMute.setIconResource(R.drawable.ic_mic)
            binding.btnMute.setBackgroundColor(getColor(R.color.surface_elevated))
        }
    }
    
    private fun toggleCamera() {
        val success = ZoomHelper.toggleVideo()
        if (success) {
            isVideoOn = ZoomHelper.isVideoOn()
            updateCameraButton()
        }
    }
    
    private fun updateCameraButton() {
        isVideoOn = ZoomHelper.isVideoOn()
        
        if (isVideoOn) {
            binding.btnCamera.setIconResource(R.drawable.ic_videocam)
            binding.btnCamera.setBackgroundColor(getColor(R.color.surface_elevated))
        } else {
            binding.btnCamera.setIconResource(R.drawable.ic_videocam_off)
            binding.btnCamera.setBackgroundColor(getColor(R.color.camera_off))
        }
    }
    
    /**
     * Switch between front and back camera
     */
    private fun flipCamera() {
        val success = ZoomHelper.switchCamera()
        if (success) {
            isBackCamera = !isBackCamera
            updateFlipCameraButton()
            
            // Auto-show self-view when camera is flipped (if it was hidden)
            if (!selfViewVisible) {
                showSelfView()
            } else {
                // Refresh self-view to show new camera
                setupSelfVideoView()
            }
        }
    }
    
    /**
     * Update flip camera button to indicate which camera is active
     */
    private fun updateFlipCameraButton() {
        if (isBackCamera) {
            // Back camera active - show purple indicator
            binding.btnFlipCamera.setBackgroundColor(getColor(R.color.back_camera_active))
        } else {
            // Front camera active - normal state
            binding.btnFlipCamera.setBackgroundColor(getColor(R.color.surface_elevated))
        }
    }
    
    /**
     * Update preview button to show current state
     */
    private fun updatePreviewButton() {
        if (selfViewVisible) {
            // Preview is visible - show active state
            binding.btnPreview.setBackgroundColor(getColor(R.color.accent_dim))
        } else {
            // Preview is hidden - normal state
            binding.btnPreview.setBackgroundColor(getColor(R.color.surface_elevated))
        }
    }
    
    private fun endCall() {
        stopAutoHideTimer()
        ZoomHelper.leaveMeeting(endIfHost = false)
    }
    
    private fun showError(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }
    
    // ZoomHelper.MeetingListener implementation
    
    override fun onMeetingStateChanged(state: ZoomHelper.MeetingState) {
        runOnUiThread {
            when (state) {
                is ZoomHelper.MeetingState.Connecting -> {
                    Log.d(TAG, "Meeting connecting...")
                    binding.textConnecting.text = getString(R.string.call_connecting)
                }
                is ZoomHelper.MeetingState.InMeeting -> {
                    Log.d(TAG, "In meeting!")
                    meetingJoined = true
                    showInMeeting()
                }
                is ZoomHelper.MeetingState.Reconnecting -> {
                    Log.d(TAG, "Reconnecting...")
                    binding.textConnecting.text = getString(R.string.call_reconnecting)
                    binding.connectingOverlay.visibility = View.VISIBLE
                }
                is ZoomHelper.MeetingState.Idle -> {
                    Log.d(TAG, "Meeting ended")
                    if (meetingJoined) {
                        // Meeting ended after we joined - close the activity
                        finish()
                    }
                }
                is ZoomHelper.MeetingState.Error -> {
                    Log.e(TAG, "Meeting error: ${state.message}")
                    showError(state.message)
                    finish()
                }
            }
        }
    }
    
    override fun onAudioStatusChanged(isMuted: Boolean) {
        runOnUiThread {
            this.isMuted = isMuted
            updateMuteButton()
        }
    }
    
    override fun onVideoStatusChanged(isVideoOn: Boolean) {
        runOnUiThread {
            this.isVideoOn = isVideoOn
            updateCameraButton()
        }
    }
    
    @Deprecated("Use OnBackPressedDispatcher", ReplaceWith("onBackPressedDispatcher"))
    override fun onBackPressed() {
        // Confirm before leaving
        if (meetingJoined) {
            endCall()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Clear keep screen on flag
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        stopAutoHideTimer()
        ZoomHelper.setMeetingListener(null)
        
        // Re-enable and restart ambient sound when leaving Zoom call
        SoundManager.enableAmbient()
        SoundManager.startAmbient()
    }
    
    companion object {
        private const val TAG = "ZoomMeetingActivity"
    }
}
