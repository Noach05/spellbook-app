import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin module: rules model, rules loader, character schema and all game logic.
// No Android dependencies, so it can later become a Kotlin Multiplatform module.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    jacoco
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(libs.kotlinx.serialization.json)
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit)
}

jacoco { toolVersion = "0.8.14" } // newer than the one of Gradle: leaves out code that the Kotlin compiler makes itself

// Coverage for SonarQube: gradlew :core:jacocoTestReport
tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports { xml.required = true }
}

tasks.test {
    // Tests read the real rule packs from rules/ (see RulesLoaderTest).
    systemProperty("rulesDir", rootProject.file("../rules").absolutePath)
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
