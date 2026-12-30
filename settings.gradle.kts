pluginManagement {
  buildscript {
    repositories {
      google()
      mavenCentral()
    }
    dependencies {
      classpath("com.android.tools:r8:9.6.3")
    }
  }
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

rootProject.name = "Kestrel"

include(":app")
include(":new-player")
