import java.util.Base64
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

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

// Launcher icon: the supplied SC shield artwork is committed base64
// (app/icon/launcher_icon.png.b64, 512x512 PNG) and generated into
// adaptive foreground + legacy/round mipmap PNGs at build time, the
// same pattern as the signing key and model above.
val iconB64 = file("icon/launcher_icon.png.b64")
if (iconB64.exists()) {
    val iconBytes = Base64.getMimeDecoder().decode(iconB64.readText())
    val source = ImageIO.read(iconBytes.inputStream())
    fun scaled(size: Int, round: Boolean): BufferedImage {
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        if (round) g.clip = Ellipse2D.Double(0.0, 0.0, size.toDouble(), size.toDouble())
        g.drawImage(source, 0, 0, size, size, null)
        g.dispose()
        return img
    }
    fun writeIcon(path: String, size: Int, round: Boolean = false) {
        val out = file(path)
        out.parentFile.mkdirs()
        ImageIO.write(scaled(size, round), "png", out)
    }
    // Adaptive icon foreground (108dp at xxxhdpi = 432px); the artwork
    // already carries generous padding, so the shield stays inside the
    // circular/squircle mask safe zone.
    writeIcon("src/main/res/drawable-nodpi/ic_launcher_foreground.png", 432)
    val densities = mapOf(
        "mdpi" to 48, "hdpi" to 72, "xhdpi" to 96,
        "xxhdpi" to 144, "xxxhdpi" to 192
    )
    for ((density, size) in densities) {
        writeIcon("src/main/res/mipmap-$density/ic_launcher.png", size)
        writeIcon("src/main/res/mipmap-$density/ic_launcher_round.png", size, round = true)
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
        versionCode = 18
        versionName = "2.7"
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
