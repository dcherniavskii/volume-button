import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing: keystore path & passwords are read from local.properties
// (git-ignored). Without them the release build stays unsigned.
val localProps = Properties().apply {
    val lp = rootProject.file("local.properties")
    if (lp.exists()) lp.inputStream().use { load(it) }
}
val hasKeystore = localProps.getProperty("keystore.path") != null

android {
    namespace = "com.volumebutton"
    compileSdk = 34

    defaultConfig {
        // Unique application identifier (changed from com.volumebutton in 2.0.0:
        // the old id was too generic; on-device the app is a separate install).
        // 2.3.0: dcherniavskii -> dch (separate install on device again).
        applicationId = "com.dch.floatingvolumebuttons"
        minSdk = 29
        targetSdk = 34
        versionCode = 30
        versionName = "2.4.0"
    }

    // Release signing: keystore path & passwords are read from local.properties
    // (git-ignored). Without them the release build stays unsigned.
    signingConfigs {
        create("release") {
            if (hasKeystore) {
                storeFile = file(localProps.getProperty("keystore.path"))
                storePassword = localProps.getProperty("keystore.storePassword")
                keyAlias = localProps.getProperty("keystore.keyAlias")
                keyPassword = localProps.getProperty("keystore.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (hasKeystore) signingConfigs.getByName("release") else null
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
