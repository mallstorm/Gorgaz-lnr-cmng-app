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

rootProject.name = "GasLK"
include(
    ":app",
    ":core:model",
    ":core:security",
    ":core:network",
    ":core:designsystem",
    ":core:database",
    ":core:data",
    ":core:reminders",
    ":core:session",
    ":feature:auth",
    ":feature:home",
    ":feature:readings",
    ":feature:receipts",
    ":feature:payments",
    ":feature:accounts",
    ":feature:settings",
    ":feature:profile",
    ":feature:service",
)
