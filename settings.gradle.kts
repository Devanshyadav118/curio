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

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    maven("https://jitpack.io") {
      content {
        includeGroup("com.github.teamnewpipe")
        includeGroup("com.github.TeamNewPipe")
      }
    }
  }
}

rootProject.name = "Curio"

include(":app")

// Reproducible composite-build hook for TeamNewPipe NewPlayer (Codeberg checkout).
// Pass -Pcurio.newplayer.dir=/path/to/pinned/NewPlayer (or configure in gradle.properties)
// once the exact Codeberg commit/tag SPDX audit is complete.
val newPlayerDir = providers.gradleProperty("curio.newplayer.dir").orNull?.let(::file)
if (newPlayerDir != null && newPlayerDir.isDirectory) {
  includeBuild(newPlayerDir) {
    dependencySubstitution {
      substitute(module("com.github.TeamNewPipe:NewPlayer")).using(project(":new-player"))
    }
  }
}

