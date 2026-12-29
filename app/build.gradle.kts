import java.util.Base64
import java.awt.RenderingHints
import java.awt.Color
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

// Fixed personal signing key: decode app/debug.keystore.b64 on the fly
// so every CI build is signed with the same key and installs as an update.
val fixedKeystoreB64 = file("debug.keystore.b64")
val fixedKeystore = file("debug.keystore")
if (!fixedKeystore.exists() && fixedKeystoreB64.exists()) {
    fixedKeystore.writeBytes(Base64.getMimeDecoder().decode(fixedKeystoreB64.readText()))
}

// NSFW model (4.8: GantMan/nsfw_model MobileNetV2 5-class):
// committed base64 split parts under app/model/ (outside assets,
// so the base64 itself is not packaged), decoded into assets at
// build time so image scanning ships with a real model in the APK.
val modelB64Parts = (file("model").listFiles { f ->
    f.name.startsWith("nsfw5_model.tflite.b64.part")
}?.sortedBy { it.name } ?: emptyList())
val modelFile = file("src/main/assets/nsfw5_model.tflite")
check(modelB64Parts.size == 8) { "nsfw5 model parts missing: ${modelB64Parts.size}/8" }
if (modelB64Parts.size == 8) {
    val joined = modelB64Parts.joinToString("") { it.readText() }
    val bytes = Base64.getMimeDecoder().decode(joined)
    if (!modelFile.exists() || modelFile.length() != bytes.size.toLong()) {
        modelFile.parentFile.mkdirs(); modelFile.writeBytes(bytes)
    }
}

// BlazeFace face-guard model (5.6): base64 under app/model/,
// decoded into assets at build time like the NSFW model.
val faceB64 = file("model/blazeface.tflite.b64")
val faceFile = file("src/main/assets/blazeface.tflite")
if (faceB64.exists()) {
    val bytes = Base64.getMimeDecoder().decode(faceB64.readText())
    if (!faceFile.exists() || faceFile.length() != bytes.size.toLong()) {
        faceFile.parentFile.mkdirs(); faceFile.writeBytes(bytes)
    }
}

// Marqo second-opinion model (6.2 ensemble veto): int8 ONNX,
// committed base64 split parts under app/model/, decoded into
// assets at build time like the other models.
val marqoB64Parts = (file("model").listFiles { f ->
    f.name.startsWith("marqo_nsfw.onnx.b64.part")
}?.sortedBy { it.name } ?: emptyList())
val marqoFile = file("src/main/assets/marqo_nsfw.onnx")
check(marqoB64Parts.size == 6) { "marqo model parts missing: ${marqoB64Parts.size}/6" }
if (marqoB64Parts.size == 6) {
    val joined = marqoB64Parts.joinToString("") { it.readText() }
    val bytes = Base64.getMimeDecoder().decode(joined)
    if (!marqoFile.exists() || marqoFile.length() != bytes.size.toLong()) {
        marqoFile.parentFile.mkdirs(); marqoFile.writeBytes(bytes)
    }
}

// Launcher icon: the original green/white shield logo (same artwork as
// res/drawable/ic_launcher_simple.xml), generated into legacy/round
// mipmap PNGs at build time. The shield is scaled to 62% around the
// centre so the WHOLE logo sits inside round/squircle launcher masks
// with a generous green margin all around, matching the older
// square icon proportion (80% filled the round mask too much). Adaptive icon (mipmap-anydpi-v26) uses the
// green background colour + padded vector foreground
// (res/drawable/ic_launcher_foreground.xml, same 62% geometry).
run {
    fun pt(size: Int, x: Double, y: Double): Pair<Double, Double> {
        val k = size / 108.0
        return (54.0 + 0.62 * (x - 54.0)) * k to (54.0 + 0.62 * (y - 54.0)) * k
    }
    fun shieldPath(size: Int): Path2D.Double {
        val path = Path2D.Double()
        var p = pt(size, 54.0, 20.0); path.moveTo(p.first, p.second)
        p = pt(size, 80.0, 32.0); path.lineTo(p.first, p.second)
        p = pt(size, 80.0, 56.0); path.lineTo(p.first, p.second)
        val c1 = pt(size, 80.0, 76.0); val c2 = pt(size, 68.0, 88.0); val e = pt(size, 54.0, 94.0)
        path.curveTo(c1.first, c1.second, c2.first, c2.second, e.first, e.second)
        val c3 = pt(size, 40.0, 88.0); val c4 = pt(size, 28.0, 76.0); val e2 = pt(size, 28.0, 56.0)
        path.curveTo(c3.first, c3.second, c4.first, c4.second, e2.first, e2.second)
        p = pt(size, 28.0, 32.0); path.lineTo(p.first, p.second)
        path.closePath()
        return path
    }
    fun checkPath(size: Int): Path2D.Double {
        val pts = listOf(46.0 to 54.0, 52.0 to 60.0, 64.0 to 46.0, 68.0 to 50.0, 52.0 to 68.0, 42.0 to 58.0)
        val path = Path2D.Double()
        pts.forEachIndexed { i, (x, y) ->
            val p = pt(size, x, y)
            if (i == 0) path.moveTo(p.first, p.second) else path.lineTo(p.first, p.second)
        }
        path.closePath()
        return path
    }
    fun writeIcon(path: String, size: Int, round: Boolean = false) {
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        if (round) g.clip = Ellipse2D.Double(0.0, 0.0, size.toDouble(), size.toDouble())
        g.color = Color(0x2E, 0x7D, 0x32)
        g.fillRect(0, 0, size, size)
        g.color = Color.WHITE
        g.fill(shieldPath(size))
        g.color = Color(0x2E, 0x7D, 0x32)
        g.fill(checkPath(size))
        g.dispose()
        val out = file(path)
        out.parentFile.mkdirs()
        ImageIO.write(img, "png", out)
    }
    val densities = mapOf(
        "mdpi" to 48, "hdpi" to 72, "xhdpi" to 96,
        "xxhdpi" to 144, "xxxhdpi" to 192
    )
    // Remove any stale SC-shield icon files a cached workspace may hold,
    // so no SC artwork can leak into the APK. The SC base64 artwork
    // (app/icon/launcher_icon.png.b64) is no longer referenced anywhere.
    file("src/main/res/drawable-nodpi/ic_launcher_foreground.png").delete()
    for ((density, size) in densities) {
        writeIcon("src/main/res/mipmap-$density/ic_launcher.png", size)
        writeIcon("src/main/res/mipmap-$density/ic_launcher_round.png", size, round = true)
        writeIcon("src/main/res/mipmap-$density/ic_launcher_green.png", size)
        writeIcon("src/main/res/mipmap-$density/ic_launcher_green_round.png", size, round = true)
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
        versionCode = 55
        versionName = "6.4"
        // 6.2: ONNX Runtime ships 4 ABIs (~64 MB native); keep the
        // two ARM ABIs phones use so the APK does not balloon.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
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
        noCompress += "onnx"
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
    // 6.2: Marqo second-opinion model runtime (candidate frames only).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.19.2")
    implementation("androidx.biometric:biometric:1.1.0")}
