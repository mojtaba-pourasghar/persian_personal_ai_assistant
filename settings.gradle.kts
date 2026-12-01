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
        // Same Maven Central content via its canonical host (some mirrors lack native AARs).
        maven("https://repo1.maven.org/maven2")
    }
}

rootProject.name = "Alita"

include(":app")
include(":core:common")
include(":core:audio")
include(":core:domain")
include(":core:security")
include(":core:data")
include(":core:platform")
include(":core:designsystem")
include(":assistant")
include(":nlp")
include(":tts")
include(":engines")
include(":controller")
include(":tools:g2p-cli")
