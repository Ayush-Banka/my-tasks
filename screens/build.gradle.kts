plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
}

// The app's own screen code, compiled a second time against the desktop build of the same toolkit.
// This is what lets screen tests and screenshots run on a computer without a phone or an emulator.
kotlin {
    sourceSets.main { kotlin.srcDir("../app/src/main/kotlin"); kotlin.include("app/tidytasks/ui/**") }
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }
}
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies {
    implementation(project(":core"))
    implementation(libs.desktop.ui)
    implementation(libs.desktop.foundation)
    implementation(libs.desktop.material3)
    testImplementation(libs.desktop.ui.test)
    testImplementation(libs.sqlite.bundled)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    val mac = System.getProperty("os.name").startsWith("Mac")
    testRuntimeOnly(if (mac) libs.skiko.macos else libs.skiko.linux)
}

tasks.test {
    maxHeapSize = "1536m"
    systemProperty("java.awt.headless", "true")
    systemProperty("screenshots", layout.buildDirectory.dir("screenshots").get().asFile.path)
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
