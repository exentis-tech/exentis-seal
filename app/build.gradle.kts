plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "tech.exentis.seal"
    compileSdk = 35

    defaultConfig {
        applicationId = "tech.exentis.seal"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "1.0.9"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Signed with the debug key so the APK installs directly (sideload).
            // Swap for your own keystore before publishing on a store.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        // Warnings like ClickableViewAccessibility must not block CI builds.
        abortOnError = false
        checkReleaseBuilds = false
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

// No third-party libraries on purpose: tiny APK, nothing running that we didn't write.
