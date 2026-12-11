pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "DriveVue"

include(":core:common")
include(":core:security")
include(":core:network")
include(":core:database")
include(":core:metadata")
include(":core:ui")
include(":feature:authentication")
include(":feature:library")
include(":feature:home")
include(":feature:details")
include(":feature:search")
include(":feature:playback")
include(":app-tv")
include(":app-companion")

