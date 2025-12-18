package com.padentech.padenportal.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.padentech.padenportal.R
import com.padentech.padenportal.databinding.FragmentConnectBinding
import com.padentech.padenportal.util.NetworkUtils
import com.padentech.padenportal.util.SoundManager
import com.padentech.padenportal.util.SoundManager.addClickSound

/**
 * Connect Fragment - First screen
 * Allows user to connect to Wifi via QR code or manual selection
 * If already connected, automatically navigates to Ready screen
 */
class ConnectFragment : Fragment() {

    private var _binding: FragmentConnectBinding? = null
    private val binding get() = _binding!!
    
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    
    // Track if we were previously connected (to detect new connections)
    private var wasConnectedOnStart = false
    private var hasNavigatedAway = false
    
    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            launchQrScanner()
        } else {
            showMessage(getString(R.string.error_camera_permission))
        }
    }
    
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        // Refresh status to show network name if permission granted
        updateConnectionStatus()
    }
    
    private val qrScannerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // Scanner closed, refresh connection status
        // If now connected, will auto-navigate to Ready
        updateConnectionStatus()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentConnectBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        // Check if user explicitly navigated here (from "Back to Connect" button)
        val skipAutoRedirect = arguments?.getBoolean("skipAutoRedirect", false) ?: false
        
        // Check initial connection state
        wasConnectedOnStart = NetworkUtils.isConnectedToInternet(requireContext())
        
        // If already connected on first app launch, go directly to Ready screen
        // But skip this if user explicitly chose to come back to this screen
        if (wasConnectedOnStart && !hasNavigatedAway && !skipAutoRedirect) {
            navigateToReady()
            return
        }
        
        setupButtons()
        setupNetworkCallback()
        requestLocationPermissionForSsid()
        updateConnectionStatus()
    }
    
    private fun requestLocationPermissionForSsid() {
        // Location permission is needed to read WiFi SSID on Android 10+
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
    
    private fun setupButtons() {
        // Add click sounds to all buttons
        binding.btnScanQr.addClickSound()
        binding.btnManualWifi.addClickSound()
        binding.btnContinue.addClickSound()
        
        binding.btnScanQr.setOnClickListener {
            checkCameraPermissionAndScan()
        }
        
        binding.btnManualWifi.setOnClickListener {
            openWifiSettings()
        }
        
        binding.btnContinue.setOnClickListener {
            navigateToReady()
        }
    }
    
    private fun checkCameraPermissionAndScan() {
        when {
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED -> {
                launchQrScanner()
            }
            shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) -> {
                showMessage(getString(R.string.permission_camera_rationale))
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
            else -> {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }
    
    private fun launchQrScanner() {
        val intent = Intent(requireContext(), QrScannerActivity::class.java)
        qrScannerLauncher.launch(intent)
    }
    
    private fun openWifiSettings() {
        val intent = NetworkUtils.createWifiSettingsIntent()
        startActivity(intent)
    }
    
    private fun setupNetworkCallback() {
        connectivityManager = requireContext().getSystemService(ConnectivityManager::class.java)
        
        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                activity?.runOnUiThread {
                    updateConnectionStatus()
                }
            }
            
            override fun onLost(network: Network) {
                activity?.runOnUiThread {
                    updateConnectionStatus()
                }
            }
            
            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities
            ) {
                activity?.runOnUiThread {
                    updateConnectionStatus()
                }
            }
        }
        
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        
        connectivityManager?.registerNetworkCallback(request, networkCallback!!)
    }
    
    private fun updateConnectionStatus() {
        if (_binding == null || hasNavigatedAway) return
        
        val isConnected = NetworkUtils.isConnectedToInternet(requireContext())
        val isWifi = NetworkUtils.isConnectedToWifi(requireContext())
        val ssid = NetworkUtils.getCurrentWifiSsid(requireContext())
        
        // Update title based on whether we're already connected
        if (isConnected) {
            binding.textTitle.text = getString(R.string.connect_title_change)
        } else {
            binding.textTitle.text = getString(R.string.connect_title)
        }
        
        // Update status text
        val statusText = when {
            isWifi && ssid != null -> getString(R.string.wifi_connected_to, ssid)
            isWifi -> getString(R.string.wifi_connected)
            isConnected -> getString(R.string.connected_mobile_data)
            else -> getString(R.string.wifi_not_connected)
        }
        binding.textConnectionStatus.text = statusText
        
        if (isConnected) {
            binding.statusIndicator.setBackgroundResource(R.drawable.bg_status_dot_connected)
            
            // Show Continue button when connected
            if (binding.btnContinue.visibility != View.VISIBLE) {
                binding.btnContinue.visibility = View.VISIBLE
                binding.btnContinue.alpha = 0f
                binding.btnContinue.animate()
                    .alpha(1f)
                    .setDuration(300)
                    .start()
            }
        } else {
            binding.statusIndicator.setBackgroundResource(R.drawable.bg_status_dot)
            binding.btnContinue.visibility = View.GONE
        }
    }
    
    private fun navigateToReady() {
        if (hasNavigatedAway) return
        hasNavigatedAway = true
        findNavController().navigate(R.id.action_connect_to_ready)
    }
    
    private fun showMessage(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    override fun onResume() {
        super.onResume()
        // Reset navigation flag if we're coming back to this screen
        hasNavigatedAway = false
        updateConnectionStatus()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        networkCallback?.let { callback ->
            connectivityManager?.unregisterNetworkCallback(callback)
        }
        _binding = null
    }
}
