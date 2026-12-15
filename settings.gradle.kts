pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "Thematic"
// The Mac build needs no Android SDK: FLOOFS_MAC_ONLY=1 leaves the phone app out.
if (System.getenv("FLOOFS_MAC_ONLY") == null) include(":app")
include(":desktop")
