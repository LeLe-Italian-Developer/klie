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
// NOTE: folder on disk is "Android App" (spaces break some Gradle/IDE paths),
// so the logical project name stays space-free.
rootProject.name = "KlieAndroid"
include(":app")
