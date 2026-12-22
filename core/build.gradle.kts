plugins {
    alias(libs.plugins.kotlin.jvm)
    jacoco
}

// Plain Kotlin with no Android in it, so every rule and every SQL statement runs in tests on a computer.
kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
        allWarningsAsErrors = true
    }
}
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies {
    api(libs.coroutines.core)
    api(libs.sqlite)
    testImplementation(libs.sqlite.bundled)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}

tasks.test {
    maxHeapSize = "1g"
    testLogging { events("failed", "skipped"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

tasks.jacocoTestReport { reports { xml.required = true } }
