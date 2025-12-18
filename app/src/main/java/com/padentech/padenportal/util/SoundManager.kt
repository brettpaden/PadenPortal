package com.padentech.padenportal.util

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import android.util.Log
import android.view.MotionEvent
import android.view.View
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.Player
import com.padentech.padenportal.R

/**
 * SoundManager - Handles all sound effects and ambient audio for the app
 * 
 * Features:
 * - Looping ambient background sound (using ExoPlayer with OGG format)
 * - Click sounds for button interactions (on touch down)
 * - Special effect sounds (power-up for transmission)
 * 
 * Uses OGG format for ambient loop - OGG has better looping support on Android
 * compared to WAV. ExoPlayer with REPEAT_MODE_ONE handles OGG looping well.
 */
object SoundManager {
    
    private const val TAG = "SoundManager"
    
    // ExoPlayer for ambient looping
    private var ambientPlayer: ExoPlayer? = null
    @Volatile private var isAmbientStopped = false
    private var appContext: Context? = null
    
    // SoundPool for short sound effects
    private var soundPool: SoundPool? = null
    private var clickSoundId: Int = 0
    private var powerGenSoundId: Int = 0
    private var effectsLoaded = false
    
    // Volume settings
    private const val AMBIENT_VOLUME = 0.3f
    private const val CLICK_VOLUME = 0.5f
    private const val POWER_GEN_VOLUME = 0.7f
    
    /**
     * Initialize the sound system
     */
    fun initialize(context: Context) {
        Log.d(TAG, "Initializing SoundManager with ExoPlayer + OGG")
        appContext = context.applicationContext
        
        // Initialize SoundPool for effects
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        
        soundPool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(audioAttributes)
            .build()
            .apply {
                setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) {
                        effectsLoaded = true
                        Log.d(TAG, "Effect sound loaded: $sampleId")
                    }
                }
            }
        
        clickSoundId = soundPool?.load(context, R.raw.click_tone, 1) ?: 0
        powerGenSoundId = soundPool?.load(context, R.raw.futuristic_power_gen, 1) ?: 0
        
        // Initialize ExoPlayer for ambient
        initializeAmbientPlayer(context)
    }
    
    private fun initializeAmbientPlayer(context: Context) {
        try {
            ambientPlayer = ExoPlayer.Builder(context).build().apply {
                // Infinite loop
                repeatMode = Player.REPEAT_MODE_ONE
                
                // Set volume
                volume = AMBIENT_VOLUME
                
                // Add error listener to detect and recover from issues
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(TAG, "ExoPlayer error: ${error.message}", error)
                        // Try to recover
                        try {
                            prepare()
                            play()
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to recover from error", e)
                        }
                    }
                    
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_IDLE -> Log.d(TAG, "ExoPlayer: IDLE")
                            Player.STATE_BUFFERING -> Log.d(TAG, "ExoPlayer: BUFFERING")
                            Player.STATE_READY -> Log.d(TAG, "ExoPlayer: READY")
                            Player.STATE_ENDED -> {
                                // This shouldn't happen with REPEAT_MODE_ONE, but just in case
                                Log.w(TAG, "ExoPlayer: ENDED (unexpected with REPEAT_MODE_ONE)")
                                if (!isAmbientStopped) {
                                    seekTo(0)
                                    play()
                                }
                            }
                        }
                    }
                })
                
                // Load the OGG file
                val uri = Uri.parse("android.resource://${context.packageName}/${R.raw.ambient_hum}")
                val mediaItem = MediaItem.fromUri(uri)
                setMediaItem(mediaItem)
                prepare()
                
                Log.d(TAG, "ExoPlayer initialized with OGG ambient sound")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing ExoPlayer", e)
        }
    }
    
    /**
     * Start playing the ambient background sound
     */
    fun startAmbient() {
        if (isAmbientStopped) {
            Log.d(TAG, "Ambient is stopped (e.g., during Zoom call), not starting")
            return
        }
        
        try {
            ambientPlayer?.let { player ->
                if (!player.isPlaying) {
                    player.play()
                    Log.d(TAG, "Ambient sound started")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting ambient sound", e)
        }
    }
    
    /**
     * Pause the ambient background sound
     */
    fun pauseAmbient() {
        if (isAmbientStopped) return
        
        try {
            ambientPlayer?.pause()
            Log.d(TAG, "Ambient sound paused")
        } catch (e: Exception) {
            Log.e(TAG, "Error pausing ambient sound", e)
        }
    }
    
    /**
     * Resume the ambient sound
     */
    fun resumeAmbient() {
        if (isAmbientStopped) {
            Log.d(TAG, "Ambient is stopped, not resuming")
            return
        }
        
        try {
            ambientPlayer?.play()
            Log.d(TAG, "Ambient sound resumed")
        } catch (e: Exception) {
            Log.e(TAG, "Error resuming ambient sound", e)
        }
    }
    
    /**
     * Stop the ambient sound completely (e.g., when entering Zoom call)
     */
    fun stopAmbient() {
        try {
            isAmbientStopped = true
            ambientPlayer?.pause()
            Log.d(TAG, "Ambient sound stopped")
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping ambient sound", e)
        }
    }
    
    /**
     * Re-enable ambient sound (e.g., when leaving Zoom call)
     */
    fun enableAmbient() {
        Log.d(TAG, "Ambient sound re-enabled")
        isAmbientStopped = false
        
        try {
            ambientPlayer?.seekTo(0)
        } catch (e: Exception) {
            Log.e(TAG, "Error seeking ambient player", e)
        }
    }
    
    /**
     * Play the click sound effect
     */
    fun playClick() {
        if (!effectsLoaded) return
        try {
            soundPool?.play(clickSoundId, CLICK_VOLUME, CLICK_VOLUME, 1, 0, 1f)
        } catch (e: Exception) {
            Log.e(TAG, "Error playing click sound", e)
        }
    }
    
    /**
     * Play the futuristic power generation sound
     */
    fun playPowerGen() {
        if (!effectsLoaded) return
        try {
            soundPool?.play(powerGenSoundId, POWER_GEN_VOLUME, POWER_GEN_VOLUME, 1, 0, 1f)
        } catch (e: Exception) {
            Log.e(TAG, "Error playing power gen sound", e)
        }
    }
    
    /**
     * Release all resources
     */
    fun release() {
        Log.d(TAG, "Releasing SoundManager resources")
        
        ambientPlayer?.release()
        ambientPlayer = null
        
        soundPool?.release()
        soundPool = null
        
        effectsLoaded = false
        appContext = null
    }
    
    /**
     * Extension function to add click sound to any View
     */
    @SuppressLint("ClickableViewAccessibility")
    fun View.addClickSound() {
        val existingListener = this.getTag(R.id.click_sound_listener_tag) as? View.OnTouchListener
        
        setOnTouchListener { v, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                playClick()
            }
            existingListener?.onTouch(v, event)
            false
        }
    }
    
    /**
     * Add click sound to multiple views at once
     */
    fun addClickSoundToViews(vararg views: View) {
        views.forEach { it.addClickSound() }
    }
}
