plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Rule packs bundled as assets/rules/<pack>/..., set by rulesPacks in gradle.properties (like rules.packs in the backend).
// The app merges them on the phone with the same loader as the backend, so it works without a server.
val rulesPacks = (findProperty("rulesPacks") as String? ?: "srd").split(",").map { it.trim() }.filter { it.isNotEmpty() }

android {
    namespace = "app.spellbook"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.spellbook"
        minSdk = 26
        targetSdk = 35
        versionCode = 21
        versionName = "0.20.1"
        buildConfigField("String", "RULES_PACKS", "\"${rulesPacks.joinToString(",")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed with this computer's debug key, like the builds already on phones: they update without losing characters
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/rulesAssets"))
}

val copyRules by tasks.registering(Sync::class) {
    from(rootProject.file("../rules")) {
        rulesPacks.forEach { include("$it/**") }
        exclude("**/_*", "**/*.md")
    }
    into(layout.buildDirectory.dir("generated/rulesAssets/rules"))
    inputs.property("packs", rulesPacks)
}
tasks.named("preBuild") { dependsOn(copyRules) }

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    // QR codes for homebrew: making them, and scanning with the camera
    implementation(libs.zxing.core)
    implementation(libs.zxing.embedded)
    debugImplementation(libs.compose.ui.tooling)
}
