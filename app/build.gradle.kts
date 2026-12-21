plugins { id("com.android.application") }

android {
    namespace = "inc.fun.joyride"
    compileSdk = 36
    defaultConfig {
        applicationId = "inc.fun.joyride"
        minSdk = 33
        targetSdk = 36
        versionCode = 29
        versionName = "0.1.28"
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
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.16.1")
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.5")
    testImplementation("junit:junit:4.13.2")
}
