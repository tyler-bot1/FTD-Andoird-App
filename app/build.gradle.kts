import java.text.SimpleDateFormat
import java.util.Date

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

/** Same instant used for [com.fullthrottlediag.app.BuildConfig.BUILD_NUMBER] this Gradle invocation. */
val ftdBuildNumber: String = SimpleDateFormat("yy.MM.dd.HHmm").format(Date())

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.fullthrottlediag.app"
    compileSdk = 36

    val buildVersionCode: Int = ((System.currentTimeMillis() / 1000L - 1735689600L) / 60L).toInt()

    defaultConfig {
        applicationId = "com.fullthrottlediag.app"
        minSdk = 26          // EncryptedSharedPreferences works reliably from API 26+
        targetSdk = 35
        versionCode = buildVersionCode
        versionName = "1.0.0-native"
        buildConfigField("String", "BUILD_NUMBER", "\"$ftdBuildNumber\"")

        // Inject build-time API base URL — override in gradle.properties for prod
        buildConfigField("String", "API_BASE_URL",
            "\"${project.findProperty("API_BASE_URL") ?: "https://full-throttle-diag-app1-dev.up.railway.app/api/"}\"")

        // Shop CRM service — separate Railway backend
        buildConfigField("String", "SHOP_API_BASE_URL",
            "\"${project.findProperty("SHOP_API_BASE_URL") ?: "https://ftd-shop-service-dev.up.railway.app/api/"}\"")

        // Observability — OTLP HTTP base (Alloy); override in gradle.properties if needed
        buildConfigField("String", "OTEL_ENDPOINT",
            "\"${project.findProperty("OTEL_ENDPOINT") ?: "https://ftd-alloy-production.up.railway.app"}\"")
        buildConfigField("String", "DEVICE_LABEL",
            "\"${project.findProperty("DEVICE_LABEL") ?: "device"}\"")
    }

    buildTypes {
        debug {
            isDebuggable = true
            applicationIdSuffix = ".debug"
            // ── MOCK OBD ── set to false to use a real BT adapter in debug builds
            buildConfigField("boolean", "MOCK_OBD", "false")
            // ── Service Procedures (OBDLink MX+ / UDS) ──
            // Phase-1 default: real-adapter execution is OFF; only the mock
            // path runs. Flip to true (or set PROCEDURES_REAL_EXECUTION=true
            // in gradle.properties) once Phase-2 hardware validation passes.
            buildConfigField("boolean", "PROCEDURES_REAL_EXECUTION",
                "${project.findProperty("PROCEDURES_REAL_EXECUTION") ?: "false"}")
            // ── OEM-enhanced PIDs (mode 22 / UDS, manufacturer-specific) ──
            // ON for dev so testers can see OEM dictionary polls in logs and chart;
            // hardware validation per make is required before flipping prod ON.
            buildConfigField("boolean", "OEM_ENHANCED_PIDS",
                "${project.findProperty("OEM_ENHANCED_PIDS") ?: "true"}")
            // Generic Mode 08 bi-directional output controls (EVAP purge, cooling
            // fan, A/C clutch). Default ON in debug so internal QA can exercise
            // the paths; release defaults OFF until per-vehicle safety review.
            buildConfigField("boolean", "BIDIR_CONTROLS_ENABLED",
                "${project.findProperty("BIDIR_CONTROLS_ENABLED") ?: "true"}")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("boolean", "MOCK_OBD", "false")
            buildConfigField("boolean", "PROCEDURES_REAL_EXECUTION",
                "${project.findProperty("PROCEDURES_REAL_EXECUTION") ?: "false"}")
            // OEM-enhanced PIDs default ON in release: every connected vehicle
            // gets manufacturer-specific Mode 22 polls (misfire counters, cam
            // phaser actual/desired, knock retard, wheel speeds…) when its WMI
            // matches a registered OemPidProvider. Override by setting
            // OEM_ENHANCED_PIDS=false in gradle.properties for a known-bad fleet.
            buildConfigField("boolean", "OEM_ENHANCED_PIDS",
                "${project.findProperty("OEM_ENHANCED_PIDS") ?: "true"}")
            // Generic Mode 08 bi-directional output controls (EVAP purge, cooling
            // fan, A/C clutch, etc.) — default OFF in release until per-vehicle
            // safety validation; same cautious pattern as PROCEDURES_REAL_EXECUTION.
            buildConfigField("boolean", "BIDIR_CONTROLS_ENABLED",
                "${project.findProperty("BIDIR_CONTROLS_ENABLED") ?: "false"}")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // Compose BOM — pins all compose versions coherently
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.foundation)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.hilt.navigation.compose)

    // Lifecycle
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.process)
    implementation(libs.lifecycle.viewmodel.compose)

    // Hilt DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.markdown.renderer.android)
    implementation(libs.markdown.renderer.m3)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.kotlinx.serialization.json)

    // Room database (offline session cache + DTC cache)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // DataStore (user preferences, theme, last-known permissions)
    implementation(libs.datastore.preferences)

    // Keystore-backed encrypted storage
    implementation(libs.security.crypto)

    // Coroutines
    implementation(libs.coroutines.android)

    // Core
    implementation(libs.core.ktx)
    implementation(libs.splashscreen)

    // Observability
    implementation(libs.timber)

    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.barcode.scanning)

    // Image loading (RO photos, inspection media) — handles http(s) URLs + data: URIs
    implementation(libs.coil.compose)

    // ElevenLabs Conversational AI — voice agent (WebRTC-based, handles STT + TTS)
    implementation("io.elevenlabs:elevenlabs-android:0.7.2")

    // USB OTG serial — CH340, CP210x, FTDI, PL2303, CDC ACM support for USB OBD adapters
    implementation(libs.usb.serial.android)

    testImplementation(libs.junit)
}

tasks.register("printFtdBuildNumber") {
    group = "verification"
    description =
        "Prints BUILD_NUMBER for this Gradle configure (matches app footer after assemble/install)."
    doLast {
        println(ftdBuildNumber)
    }
}
