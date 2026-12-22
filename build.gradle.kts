plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

subprojects {
    // Exact versions of every library are recorded in gradle.lockfile and must match.
    dependencyLocking {
        lockAllConfigurations()
        // The drawing engine for screen tests differs per computer (Mac or Linux) and is never shipped.
        ignoredDependencies.add("org.jetbrains.skiko:*")
    }
}
