pluginManagement { repositories {
        maven { url = uri("https://jitpack.io") } google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "QrCodeStudio"
include(":app")
