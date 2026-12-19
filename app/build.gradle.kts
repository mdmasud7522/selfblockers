plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.selfblock.guardian"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.selfblock.guardian"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "1.2"
    }

    // Fixed personal signing key: decode app/debug.keystore.b64 on the fly
    // so every CI build is signed with the same key and installs as an update.
    val fixedKeystoreB64 = file("debug.keystore.b64")
    val fixedKeystore = file("debug.keystore")
    if (!fixedKeystore.exists() && fixedKeystoreB64.exists()) {
        fixedKeystore.writeBytes(
            java.util.Base64.getMimeDecoder().decode(fixedKeystoreB64.readText())
        )
    }
    // so every build installs as an update over the previous one.
    signingConfigs {
        create("fixed") {
            val keystoreFile = file("debug.keystore")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storeType = "PKCS12"
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        debug {
            if (file("debug.keystore").exists()) {
                signingConfig = signingConfigs.getByName("fixed")
            }
        }
        release {
            isMinifyEnabled = false
            if (file("debug.keystore").exists()) {
                signingConfig = signingConfigs.getByName("fixed")
            }
        }
    }
    androidResources {
        noCompress += "tflite"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.tensorflow:tensorflow-lite:2.14.0")
    implementation("org.tensorflow:tensorflow-lite-support:0.4.4")
    implementation("androidx.biometric:biometric:1.1.0")}