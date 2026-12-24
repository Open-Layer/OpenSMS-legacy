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
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "OpenSMS"

// Module boundaries: docs/adr/0004-application-architecture.md
include(":app")
include(":core:model")
include(":core:telephony")
include(":core:data")
include(":core:messaging")
include(":feature:messaging")
include(":feature:gateway")
