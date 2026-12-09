plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.volumebutton"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.volumebutton"
        minSdk = 29
        targetSdk = 34
        versionCode = 23
        versionName = "1.12.2"
    }

    // Release signing: keystore path & passwords are read from local.properties
    // (git-ignored). Without them the release build stays unsigned.
    signingConfigs {
        create("release") {
            val props = java.util.Properties()
            val lp = rootProject.file("local.properties")
            if (lp.exists()) lp.inputStream().use { props.load(it) }
            val path = props.getProperty("keystore.path")
            if (path != null) {
                storeFile = file(path)
                storePassword = props.getProperty("keystore.storePassword")
                keyAlias = props.getProperty("keystore.keyAlias")
                keyPassword = props.getProperty("keystore.keyPassword")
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
            val ksPath = java.util.Properties().apply {
                val lp = rootProject.file("local.properties")
                if (lp.exists()) lp.inputStream().use { load(it) }
            }.getProperty("keystore.path")
            signingConfig = if (ksPath != null) signingConfigs.getByName("release") else null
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
