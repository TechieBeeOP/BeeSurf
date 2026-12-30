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
    // GeckoView is published only on Mozilla's Maven repo; limit it to org.mozilla.geckoview
    maven {
      url = uri("https://maven.mozilla.org/maven2/")
      content {
        includeGroupByRegex("org\\.mozilla\\.geckoview.*")
      }
    }
  }
}

rootProject.name = "BeeSurf"

include(":app")
