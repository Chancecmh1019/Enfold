pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Enfold"
include(":androidApp", ":shared")

if (providers.gradleProperty("enfoldLocalAi").orNull == "true") include(":local_ai")

if (providers.gradleProperty("enfoldPlayAi").orNull == "true") {
    include(":play_lfm", ":play_granite", ":play_realigned", ":play_speech")
}
