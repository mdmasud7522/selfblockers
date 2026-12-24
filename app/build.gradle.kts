import java.util.Base64

// Fixed personal signing key: decode app/debug.keystore.b64 on the fly
// so every CI build is signed with the same key and installs as an update.
val fixedKeystoreB64 = file("debug.keystore.b64")
val fixedKeystore = file("debug.keystore")
if (!fixedKeystore.exists() && fixedKeystoreB64.exists()) {
    fixedKeystore.writeBytes(Base64.getMimeDecoder().decode(fixedKeystoreB64.readText()))
}

// NSFW model: committed base64 (split parts) and decoded into assets at
// build time, so image scanning ships with a real model in the APK.
val modelB64Parts = (file("src/main/assets").listFiles { f ->
    f.name.startsWith("nsfw_model.tflite.b64.part")
}?.sortedBy { it.name } ?: emptyList())
val modelFile = file("src/main/assets/nsfw_model.tflite")
if (modelB64Parts.size == 6) {
    val joined = modelB64Parts.joinToString("") { it.readText() }
    val bytes = Base64.getMimeDecoder().decode(joined)
    if (!modelFile.exists() || modelFile.length() != bytes.size.toLong()) {
        modelFile.writeBytes(bytes)
    }
}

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
        versionCode = 15
        versionName = "2.4"
    }

    signingConfigs {
        create("fixed") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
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