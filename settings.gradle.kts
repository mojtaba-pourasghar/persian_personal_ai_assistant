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

rootProject.name = "Aria"

include(":app")
include(":core:common")
include(":core:domain")
include(":core:security")
include(":core:data")
include(":core:platform")
include(":core:designsystem")
include(":assistant")
