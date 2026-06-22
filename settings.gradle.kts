pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "wordiy-android-sdk"

include(":wordiy-core")
include(":wordiy-views")
include(":demo")
// :wordiy-compose is post-v1 (see docs/COMPOSE_ADAPTER) — not included yet.
