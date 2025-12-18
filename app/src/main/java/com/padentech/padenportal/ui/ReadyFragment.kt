package com.padentech.padenportal.ui

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AnimationUtils
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.core.os.bundleOf
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.padentech.padenportal.R
import com.padentech.padenportal.databinding.FragmentReadyBinding
import com.padentech.padenportal.util.NetworkUtils
import com.padentech.padenportal.util.SoundManager
import com.padentech.padenportal.util.SoundManager.addClickSound
import com.padentech.padenportal.zoom.ZoomHelper

/**
 * Ready Fragment - Shows the big BEGIN TRANSMISSION button
 * Leads to the Zoom meeting when pressed
 */
class ReadyFragment : Fragment() {

    private var _binding: FragmentReadyBinding? = null
    private val binding get() = _binding!!
    
    private var pulseAnimator: AnimatorSet? = null
    
    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.all { it.value }
        if (allGranted) {
            startTransmission()
        } else {
            hideLoading()
            showMessage(getString(R.string.error_audio_permission))
        }
    }
    
    private val zoomMeetingLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        // Meeting ended, hide loading
        hideLoading()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReadyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupButtons()
        startPulseAnimation()
    }
    
    private fun setupButtons() {
        // Add click sounds to buttons
        binding.btnBack.addClickSound()
        // Begin Transmission gets special power sound - handled in onBeginTransmissionClicked
        binding.btnBeginTransmission.addClickSound()
        
        binding.btnBeginTransmission.setOnClickListener {
            onBeginTransmissionClicked()
        }
        
        binding.btnBack.setOnClickListener {
            // Navigate back with skipAutoRedirect=true so user can stay on Connect screen
            findNavController().navigate(
                R.id.action_ready_to_connect,
                bundleOf("skipAutoRedirect" to true)
            )
        }
    }
    
    private fun startPulseAnimation() {
        // Only animate the glow ring - keep button steady so text doesn't move
        val glowScaleX = ObjectAnimator.ofFloat(binding.glowRing, "scaleX", 1f, 1.15f, 1f)
        val glowScaleY = ObjectAnimator.ofFloat(binding.glowRing, "scaleY", 1f, 1.15f, 1f)
        val glowAlpha = ObjectAnimator.ofFloat(binding.glowRing, "alpha", 0.4f, 1f, 0.4f)
        
        pulseAnimator = AnimatorSet().apply {
            playTogether(glowScaleX, glowScaleY, glowAlpha)
            duration = 1800
            interpolator = AccelerateDecelerateInterpolator()
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (_binding != null) {
                        start() // Loop the animation
                    }
                }
            })
            start()
        }
    }
    
    private fun onBeginTransmissionClicked() {
        // Play the futuristic power-up sound when Begin Transmission is clicked
        SoundManager.playPowerGen()
        
        // Check network first
        if (!NetworkUtils.hasUsableConnection(requireContext())) {
            showMessage(getString(R.string.error_no_internet))
            return
        }
        
        // Check and request permissions
        val requiredPermissions = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
        
        val notGranted = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
        }
        
        if (notGranted.isEmpty()) {
            startTransmission()
        } else {
            permissionsLauncher.launch(notGranted.toTypedArray())
        }
    }
    
    private fun startTransmission() {
        showLoading()
        
        // Ensure Zoom SDK is initialized before proceeding
        // This handles the race condition where user clicks before async init completes
        ZoomHelper.ensureInitialized(requireContext()) { success ->
            // Make sure we're still attached to UI
            if (_binding == null) return@ensureInitialized
            
            if (!success) {
                hideLoading()
                val detail = ZoomHelper.getInitStatusDetail()
                showMessage("${getString(R.string.error_zoom_init)}: $detail")
                return@ensureInitialized
            }
            
            // Double-check SDK is ready
            if (!ZoomHelper.isReady()) {
                hideLoading()
                val detail = ZoomHelper.getInitStatusDetail()
                showMessage("${getString(R.string.error_zoom_init)}: $detail")
                return@ensureInitialized
            }
            
            // Launch Zoom meeting activity
            val intent = Intent(requireContext(), ZoomMeetingActivity::class.java)
            zoomMeetingLauncher.launch(intent)
        }
    }
    
    private fun showLoading() {
        binding.btnBeginTransmission.isEnabled = false
        binding.btnBeginTransmission.alpha = 0.5f
        binding.textStatus.visibility = View.VISIBLE
        binding.progressConnecting.visibility = View.VISIBLE
    }
    
    private fun hideLoading() {
        binding.btnBeginTransmission.isEnabled = true
        binding.btnBeginTransmission.alpha = 1f
        binding.textStatus.visibility = View.GONE
        binding.progressConnecting.visibility = View.GONE
    }
    
    private fun showMessage(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        pulseAnimator?.cancel()
        _binding = null
    }
}

