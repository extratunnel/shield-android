// SPDX-License-Identifier: AGPL-3.0-only
// SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
// ExtraTunnel for Android: an open-source device security app (ten shields, two more coming), which also carries the original
// AI shield (a VPN-style client that points this phone's browsers at a paired ExtraTunnel gateway).
// Kotlin is compiled by AGP 9's built-in Kotlin support; Compose needs only the compiler plugin; Room uses KSP.
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Release signing is optional and lives outside the repository. It is set up only when ET_RELEASE_PASSWORD is in the
// environment and the keystore exists: ET_RELEASE_KEYSTORE (default ~/.extratunnel-signing/android/release.jks), key
// alias ET_RELEASE_ALIAS (default "extratunnel"). Without them, tests and debug builds work as usual and release
// builds come out unsigned. See docs/releasing.md. Never commit a keystore or its password.
val releaseKeystore = file(System.getenv("ET_RELEASE_KEYSTORE")
    ?: (System.getProperty("user.home") + "/.extratunnel-signing/android/release.jks"))
val releasePassword: String? = System.getenv("ET_RELEASE_PASSWORD")?.takeIf { it.isNotEmpty() }
val releaseAlias: String = System.getenv("ET_RELEASE_ALIAS") ?: "extratunnel"

android {
    namespace = "ai.extratunnel.phone"
    compileSdk = 36

    defaultConfig {
        applicationId = "ai.extratunnel.phone"
        minSdk = 29
        targetSdk = 36
        versionCode = 7
        versionName = "1.3.2"
        buildConfigField("String", "API_BASE", "\"https://api.extratunnel.ai\"")
    }

    signingConfigs {
        if (releaseKeystore.exists() && releasePassword != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releasePassword
                keyAlias = releaseAlias
                keyPassword = releasePassword
            }
        }
    }

    buildTypes {
        debug {
            // Debug builds may show the offline demo-mode switch (Settings), clearly labelled. Release builds never do.
            buildConfigField("Boolean", "DEMO_ALLOWED", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("Boolean", "DEMO_ALLOWED", "false")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // The demo build: a release build (not debuggable) that may show the offline demo switch. Its own
        // application id (ai.extratunnel.phone.demo), so it installs beside the real app and can't replace it.
        create("demo") {
            initWith(getByName("release"))
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
            isDebuggable = false
            buildConfigField("Boolean", "DEMO_ALLOWED", "true")
            matchingFallbacks += listOf("release")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/*.kotlin_module")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":insights"))
    val composeBom = platform("androidx.compose:compose-bom:2025.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")

    val camerax = "1.5.0"
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    implementation("com.google.zxing:core:3.5.3")

    val room = "2.8.4"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("io.michaelrocks:libphonenumber-android:9.0.40")
    // SMS User Consent API: reads the one sign-in code from an SMS after the person taps Allow (no SMS permission).
    implementation("com.google.android.gms:play-services-auth-api-phone:18.3.1")
    // play-services pulls Fragment 1.0; the ActivityResult APIs need 1.3+.
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    // ExtraTunnel Browser: WebView profiles, so incognito tabs keep their own cookies and storage and are wiped on close.
    implementation("androidx.webkit:webkit:1.14.0")

    testImplementation("junit:junit:4.13.2")
    // android.jar's org.json is a stub in local unit tests; the real one runs the same parsing code.
    testImplementation("org.json:json:20261213")
}
