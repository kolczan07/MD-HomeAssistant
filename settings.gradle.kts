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
        // Biblioteka głośnika Music Assistant; GitHub Packages zawsze wymaga tokenu
        maven("https://maven.pkg.github.com/music-assistant/mobile-app") {
            credentials {
                username = System.getenv("GITHUB_ACTOR")
                password = System.getenv("GITHUB_TOKEN")
            }
            content { includeGroup("io.github.music-assistant") }
        }
    }
}
rootProject.name = "MD-HomeAssistant"
include(":app")
