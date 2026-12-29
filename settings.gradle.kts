pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // The colour picker only; both go with it.
        maven("https://jitpack.io") {
            content { includeGroup("com.github.Kunzisoft") }
        }
    }
}

rootProject.name = "Custodian"
include(":app")
include(":database")
include(":crypto")
include(":icon-pack")
include(":icon-pack:classic")
include(":icon-pack:material")
