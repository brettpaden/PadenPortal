package com.padentech.padenportal.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.padentech.padenportal.databinding.ActivityQrScannerBinding
import com.padentech.padenportal.util.NetworkUtils
import com.padentech.padenportal.util.SoundManager
import com.padentech.padenportal.util.SoundManager.addClickSound
import com.padentech.padenportal.util.WifiCredentials
import com.padentech.padenportal.util.WifiQrParser
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * QR Scanner Activity
 * Uses CameraX and ML Kit to scan Wi-Fi QR codes
 */
class QrScannerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityQrScannerBinding
    private lateinit var cameraExecutor: ExecutorService
    
    private var imageAnalyzer: ImageAnalysis? = null
    private var camera: Camera? = null
    private var isProcessing = false
    private var foundCredentials: WifiCredentials? = null
    private var isConnecting = false
    private var isWaitingForActivityResult = false
    private var activityResultLaunchTime: Long = 0

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startCamera()
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        binding = ActivityQrScannerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        hideSystemUI()
        
        cameraExecutor = Executors.newSingleThreadExecutor()
        
        setupButtons()
        checkCameraPermission()
    }
    
    private fun hideSystemUI() {
        window.insetsController?.let { controller ->
            controller.hide(WindowInsets.Type.systemBars())
            controller.systemBarsBehavior = 
                WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
    
    private fun setupButtons() {
        // Add click sounds to buttons
        binding.btnCancel.addClickSound()
        binding.btnConnectWifi.addClickSound()
        
        binding.btnCancel.setOnClickListener {
            finish()
        }
        
        binding.btnConnectWifi.setOnClickListener {
            foundCredentials?.let { credentials ->
                connectToWifi(credentials)
            }
        }
    }
    
    private fun connectToWifi(credentials: WifiCredentials) {
        // Prevent double-clicking
        if (isConnecting) {
            Log.d(TAG, "connectToWifi: Already connecting, ignoring")
            return
        }
        if (isWaitingForActivityResult) {
            Log.d(TAG, "connectToWifi: Waiting for activity result, ignoring")
            return
        }
        
        isConnecting = true
        Log.d(TAG, "connectToWifi: Starting connection to ${credentials.ssid}")
        
        // Show connecting state
        binding.btnConnectWifi.isEnabled = false
        binding.btnConnectWifi.text = "Connecting..."
        
        NetworkUtils.connectToWifi(
            activity = this,
            credentials = credentials,
            onNeedsActivityResult = {
                // Android 11+ launches a system activity, wait for result
                Log.d(TAG, "connectToWifi: System dialog launched, waiting for result...")
                isWaitingForActivityResult = true
                activityResultLaunchTime = System.currentTimeMillis()
            },
            onSuccess = {
                if (isFinishing || isDestroyed) return@connectToWifi
                
                Log.d(TAG, "connectToWifi: Success callback - network ${credentials.ssid}")
                isConnecting = false
                isWaitingForActivityResult = false
                binding.btnConnectWifi.text = "Network Added!"
                
                // Close scanner after brief delay to show success
                binding.root.postDelayed({
                    setResult(RESULT_OK)
                    finish()
                }, 1000)
            },
            onFailure = { errorMessage ->
                if (isFinishing || isDestroyed) return@connectToWifi
                
                Log.e(TAG, "connectToWifi: Failure - $errorMessage")
                isConnecting = false
                isWaitingForActivityResult = false
                binding.btnConnectWifi.isEnabled = true
                binding.btnConnectWifi.text = "Connect"
                
                // Show error and offer manual connection option
                showConnectionError(errorMessage, credentials.ssid)
            }
        )
    }
    
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        
        val elapsed = System.currentTimeMillis() - activityResultLaunchTime
        Log.d(TAG, "onActivityResult: requestCode=$requestCode, resultCode=$resultCode, " +
                "isWaiting=$isWaitingForActivityResult, elapsed=${elapsed}ms")
        
        if (!isWaitingForActivityResult) {
            Log.d(TAG, "onActivityResult: Not waiting for result, ignoring")
            return
        }
        
        // Check if the system returned suspiciously fast (< 500ms) which means
        // no dialog was actually shown to the user
        if (elapsed < 500 && resultCode == RESULT_OK) {
            Log.w(TAG, "onActivityResult: System returned too fast (${elapsed}ms), dialog may not have shown")
            Log.w(TAG, "onActivityResult: Falling back to manual WiFi settings")
            
            isConnecting = false
            isWaitingForActivityResult = false
            
            foundCredentials?.let { credentials ->
                showConnectionError(
                    "System could not show the save dialog. Please add the network manually.",
                    credentials.ssid
                )
            }
            return
        }
        
        val handled = NetworkUtils.handleWifiAddResult(
            requestCode = requestCode,
            resultCode = resultCode,
            data = data,
            context = this,
            expectedSsid = foundCredentials?.ssid,
            onSuccess = {
                if (isFinishing || isDestroyed) return@handleWifiAddResult
                
                Log.d(TAG, "onActivityResult: Success - WiFi network saved")
                isConnecting = false
                isWaitingForActivityResult = false
                binding.btnConnectWifi.text = "Network Saved!"
                
                // Close scanner after brief delay to show success
                binding.root.postDelayed({
                    setResult(RESULT_OK)
                    finish()
                }, 1500)
            },
            onFailure = { errorMessage ->
                if (isFinishing || isDestroyed) return@handleWifiAddResult
                
                Log.e(TAG, "onActivityResult: Failure - $errorMessage")
                isConnecting = false
                isWaitingForActivityResult = false
                binding.btnConnectWifi.isEnabled = true
                binding.btnConnectWifi.text = "Connect"
                
                foundCredentials?.let { credentials ->
                    showConnectionError(errorMessage, credentials.ssid)
                }
            }
        )
        
        if (!handled) {
            Log.d(TAG, "onActivityResult: Not our request code, ignoring")
            isWaitingForActivityResult = false
        }
    }
    
    private fun showConnectionError(message: String, ssid: String) {
        // Show error card with option to try manually
        binding.textSsid.text = "$ssid\n\n$message\n\nTap 'Open Settings' to connect manually."
        binding.btnConnectWifi.text = "Open Settings"
        binding.btnConnectWifi.setOnClickListener {
            openWifiSettingsWithSSID(ssid)
        }
    }
    
    private fun checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            
            // Preview use case
            val preview = Preview.Builder()
                .build()
                .also {
                    it.surfaceProvider = binding.cameraPreview.surfaceProvider
                }
            
            // Image analysis for barcode scanning
            imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor, QrCodeAnalyzer { qrContent ->
                        onQrCodeScanned(qrContent)
                    })
                }
            
            // Select back camera
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            
            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    this, 
                    cameraSelector, 
                    preview, 
                    imageAnalyzer
                )
            } catch (e: Exception) {
                Log.e(TAG, "Camera binding failed", e)
            }
            
        }, ContextCompat.getMainExecutor(this))
    }
    
    private fun onQrCodeScanned(content: String) {
        if (isProcessing) return
        
        // Try to parse as Wi-Fi QR code
        val credentials = WifiQrParser.parse(content)
        
        if (credentials != null) {
            isProcessing = true
            foundCredentials = credentials
            
            runOnUiThread {
                showWifiFoundCard(credentials)
            }
        }
    }
    
    private fun showWifiFoundCard(credentials: WifiCredentials) {
        binding.cardWifiFound.visibility = View.VISIBLE
        binding.textSsid.text = credentials.ssid
        
        // Animate the card appearance
        binding.cardWifiFound.alpha = 0f
        binding.cardWifiFound.translationY = 50f
        binding.cardWifiFound.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(300)
            .start()
    }
    
    private fun openWifiSettingsWithSSID(ssid: String) {
        // Open the system Wi-Fi settings panel
        // The user will see the SSID they scanned and can connect
        val intent = NetworkUtils.createWifiConnectIntent(ssid)
        startActivity(intent)
        
        // Close the scanner after a brief delay
        binding.root.postDelayed({
            finish()
        }, 500)
    }
    
    /**
     * ML Kit barcode analyzer
     */
    private inner class QrCodeAnalyzer(
        private val onQrFound: (String) -> Unit
    ) : ImageAnalysis.Analyzer {
        
        private val scanner = BarcodeScanning.getClient()
        
        @androidx.camera.core.ExperimentalGetImage
        override fun analyze(imageProxy: ImageProxy) {
            val mediaImage = imageProxy.image
            if (mediaImage != null) {
                val image = InputImage.fromMediaImage(
                    mediaImage,
                    imageProxy.imageInfo.rotationDegrees
                )
                
                scanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        for (barcode in barcodes) {
                            if (barcode.format == Barcode.FORMAT_QR_CODE) {
                                barcode.rawValue?.let { value ->
                                    onQrFound(value)
                                }
                            }
                        }
                    }
                    .addOnCompleteListener {
                        imageProxy.close()
                    }
            } else {
                imageProxy.close()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
    
    companion object {
        private const val TAG = "QrScannerActivity"
    }
}

