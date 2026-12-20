plugins { id("com.android.application") }

android {
    namespace = "inc.fun.joyride"
    compileSdk = 36
    defaultConfig {
        applicationId = "inc.fun.joyride"
        minSdk = 33
        targetSdk = 36
        versionCode = 28
        versionName = "0.1.27"
        ndk { abiFilters += "arm64-v8a" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        debug { applicationIdSuffix = ".debug" }
    }
}

dependencies {
    implementation("com.alphacephei:vosk-android:0.3.75")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.16.1")
    // CPU-only GGUF runtime for the Persian-first Qwen3.5 0.8B model.
    implementation("dev.ffmpegkit-maintained:llama-android:0.1.1")
    // LiteRT-LM 0.16.1 runtime bytecode requires the published SendChannel bridge.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
}
