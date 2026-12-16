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
    }
}

rootProject.name = "spellbook"

// Pure Kotlin game logic (no Android). Builds and tests with only a JDK.
include(":core")
// The same logic as JavaScript, for the web version. Only its own tasks need Node.
include(":web-core")

// The Android app needs the Android SDK. Android Studio writes its location to local.properties;
// without an SDK the app module is skipped so `gradlew :core:test` still works.
val localProps = file("local.properties").takeIf { it.exists() }?.readText().orEmpty()
val hasSdk = localProps.contains("sdk.dir") || System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null
if (hasSdk) include(":app") else println("Android SDK not found: building :core only (open the android/ folder in Android Studio to get the app module).")
