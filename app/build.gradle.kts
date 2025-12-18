import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// Load secrets from secrets.properties if it exists
val secretsFile = rootProject.file("secrets.properties")
val secrets = Properties()
if (secretsFile.exists()) {
    secrets.load(secretsFile.inputStream())
}

android {
    namespace = "com.padentech.padenportal"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.padentech.padenportal"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Zoom meeting configuration - loaded from secrets.properties or uses placeholder
        // These are fallbacks; primary config should be in device_config.json
        buildConfigField("String", "ZOOM_MEETING_ID", "\"${secrets.getProperty("ZOOM_MEETING_ID", "")}\"")
        buildConfigField("String", "ZOOM_MEETING_PASSWORD", "\"${secrets.getProperty("ZOOM_MEETING_PASSWORD", "")}\"")
        buildConfigField("String", "ZOOM_DISPLAY_NAME", "\"${secrets.getProperty("ZOOM_DISPLAY_NAME", "Paden Portal")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    
    kotlinOptions {
        jvmTarget = "17"
    }
    
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // For Zoom SDK
        jniLibs {
            useLegacyPackaging = true
        }
    }
    
    lint {
        // Suppress Zoom SDK resource format warnings
        disable += "StringFormatInvalid"
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    // Core Android
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    
    // Splash Screen (required by Zoom SDK)
    implementation("androidx.core:core-splashscreen:1.0.1")
    
    // ExoPlayer (required by Zoom SDK for media playback)
    implementation("com.google.android.exoplayer:exoplayer-core:2.17.1")
    implementation("com.google.android.exoplayer:exoplayer-ui:2.17.1")
    
    // Lottie (required by Zoom SDK for animations)
    implementation("com.airbnb.android:lottie:4.0.0")
    
    // Google Tink (required by Zoom SDK for encryption)
    implementation("com.google.crypto.tink:tink-android:1.7.0")
    
    // WorkManager (required by Zoom SDK)
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    
    // Glide (required by Zoom SDK for image loading)
    implementation("com.github.bumptech.glide:glide:4.11.0")
    
    // Additional Zoom SDK dependencies
    implementation("com.google.protobuf:protobuf-javalite:4.28.2")
    implementation("androidx.browser:browser:1.4.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha05")
    implementation("androidx.window:window:1.1.0")
    implementation("androidx.webkit:webkit:1.9.0")
    
    // Navigation
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    
    // Lifecycle
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.process)
    
    // CameraX for QR scanning
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    
    // ML Kit Barcode Scanning
    implementation(libs.mlkit.barcode)
    
    // Zoom Meeting SDK - loaded from local AAR files in app/libs/
    // Download from: https://marketplace.zoom.us/docs/sdk/native-sdks/android/getting-started/install-sdk
    // Place mobilertc.aar and commonlib.aar in app/libs/
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))
    
    // Gson for config parsing
    implementation(libs.gson)
    
    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
