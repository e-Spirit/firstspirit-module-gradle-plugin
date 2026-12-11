pluginManagement {
    repositories {
        // Plugin Portal first: Artifactory answers the jar probe for POM-only plugin markers with an HTML page (HTTP 200)
        gradlePluginPortal()
        val artifactory_username: String by settings
        val artifactory_password: String by settings
        maven(url = "https://artifactory.e-spirit.de/artifactory/repo/") {
            credentials {
                username = artifactory_username
                password = artifactory_password
            }
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "test-project"

include("server", "module", "web", "fsm")

// Consume the FSMGP under development from this repo via composite build.
includeBuild("../")
