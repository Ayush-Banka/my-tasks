pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal { content { includeGroupByRegex("org\\.gradle.*") } }
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "my-tasks"
include(":core", ":app")
// Draws the app's real screens on a computer, for screen tests and screenshots. Never shipped.
include(":screens")
