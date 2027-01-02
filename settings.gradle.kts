pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Enfold"
include(":androidApp", ":shared")

if (providers.gradleProperty("enfoldLocalAi").orNull == "true") include(":local_ai")

if (providers.gradleProperty("enfoldPlayAi").orNull == "true") {
    include(":play_lfm25_26b", ":play_granite_dense", ":play_lfm2_700m", ":play_gemma3_1b", ":play_lfm2_12b", ":play_speech")
}
