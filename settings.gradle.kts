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
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "openiptv"

include(
    ":app",
    ":feature:mobile",
    ":feature:tv",
    ":core:ui",
    ":core:presentation",
    ":core:domain",
    ":core:playback",
    ":core:data",
    ":core:parser",
    ":core:model",
    ":decoder-ffmpeg",
    ":rtmp-client",
)
