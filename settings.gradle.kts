pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Required by the official sherpa-onnx Android Piper TTS sample.
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "OpenJarvisMobile"
include(":app")
