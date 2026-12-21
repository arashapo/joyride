pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Sherpa-ONNX is published through JitPack; keep it off Maven Central
        // so transient Central rate limits do not block the Android test build.
        maven {
            url = uri("https://jitpack.io")
            content { includeGroup("com.github.k2-fsa.sherpa-onnx") }
        }
        google()
        mavenCentral()
    }
}
rootProject.name = "Joyride"
include(":app")
