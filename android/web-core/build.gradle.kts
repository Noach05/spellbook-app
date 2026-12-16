// The rules logic of core/ as JavaScript, for the web version (pwa/). It compiles the same files; only PlatformJs.kt is
// its own, because a browser has no Java. Build: gradlew :web-core:jsBrowserProductionLibraryDistribution
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

rootProject.plugins.withType<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsRootPlugin> {
    rootProject.the<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec>().download = false
}
plugins.withType<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin> {
    the<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec>().download = false
}

// Computers can write the lock file a little differently: say so, but don't stop the build
plugins.withType<org.jetbrains.kotlin.gradle.targets.js.npm.NpmResolverPlugin> {
    rootProject.the<org.jetbrains.kotlin.gradle.targets.js.npm.NpmExtension>().packageLockMismatchReport = org.jetbrains.kotlin.gradle.targets.js.npm.LockFileMismatchReport.WARNING
}

/** Files in core/ that need Java: files, networking, compression. The D&D Beyond import is left out of the web version on purpose. */
val javaOnly = listOf("Platform.kt", "CharacterStore.kt", "HomebrewStore.kt", "DdbImport.kt")
val javaOnlyTests = listOf("FilesTest.kt", "Fixtures.kt", "DdbImportTest.kt")

kotlin {
    js(IR) {
        moduleName = "spellbook-core"
        useEsModules()
        browser { testTask { enabled = false } }
        nodejs { testTask { useMocha { timeout = "60s" } } }
        binaries.library()
        compilerOptions { freeCompilerArgs.add("-opt-in=kotlin.js.ExperimentalJsExport") }
    }
    sourceSets {
        jsMain {
            kotlin.srcDir(rootProject.file("core/src/main/kotlin"))
            kotlin.exclude(javaOnly.map { "**/$it" })
            dependencies {
                implementation(libs.kotlinx.serialization.json)
                implementation(npm("fflate", "0.8.2"))
            }
        }
        jsTest {
            kotlin.srcDir(rootProject.file("core/src/test/kotlin"))
            kotlin.exclude(javaOnlyTests.map { "**/$it" })
            dependencies { implementation(kotlin("test")) }
        }
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.targets.js.testing.KotlinJsTest>().configureEach {
    environment("RULES_DIR", rootProject.file("../rules").absolutePath)
    environment("GOLDEN_DIR", rootProject.file("core/src/test/resources/golden").absolutePath)
    inputs.dir(rootProject.file("../rules"))
}
