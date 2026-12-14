pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        /* مستودع محلي فيه tracing وstdlib اللي مش في الكاش، عشان نشيل datastore */
        maven { url = uri("/downloads/m2/m2") }
    }
}
rootProject.name = "MasaadAssistant"
include(":app")
