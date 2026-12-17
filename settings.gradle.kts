pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories {
    if (System.getenv("GITHUB_ACTIONS") == "true") {
        exclusiveContent {
            forRepository { maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") } }
            filter { includeVersion("org.jetbrains.kotlin", "kotlin-compiler-embeddable", "2.4.20") }
        }
    }
    google()
    mavenCentral()
} }
rootProject.name = "nailong"
include(":app", ":coui", ":coui-icons")
