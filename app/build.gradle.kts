import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.boardlens.recognitionlab"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.boardlens.recognitionlab"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        // This lab is currently targeted at the user's ARM64 Android phone.
        // Excluding unused ABIs avoids packaging duplicate OpenCV/ONNX native libraries.
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

val chessTalAsset = layout.projectDirectory.file("src/main/assets/chesstal.onnx")
val downloadChessTalModel by tasks.registering {
    outputs.file(chessTalAsset)
    doLast {
        val target = chessTalAsset.asFile
        if (!target.exists() || target.length() < 1_000_000L) {
            target.parentFile.mkdirs()
            val temporary = target.resolveSibling("chesstal.onnx.download")
            val connection = URL("https://huggingface.co/tuliovianna/chess-diagram-to-fen/resolve/main/modelo_cnn.onnx").openConnection().apply {
                connectTimeout = 30_000
                readTimeout = 120_000
                setRequestProperty("User-Agent", "BoardLens-Recognition-Lab")
            }
            connection.getInputStream().use { input -> temporary.outputStream().use { output -> input.copyTo(output) } }
            require(temporary.length() in 1_000_000L..10_000_000L) {
                "ChessTal ONNX download looks invalid (${temporary.length()} bytes)."
            }
            if (target.exists()) target.delete()
            check(temporary.renameTo(target)) { "Could not place ChessTal ONNX model in app assets." }
        }
    }
}
tasks.named("preBuild").configure { dependsOn(downloadChessTalModel) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.opencv:opencv:4.10.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
