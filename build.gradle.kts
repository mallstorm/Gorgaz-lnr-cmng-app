plugins {
    id("com.android.application") version "9.3.0" apply false
    id("com.android.library") version "9.3.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.21" apply false
    id("com.google.devtools.ksp") version "2.3.10" apply false
    id("com.google.dagger.hilt.android") version "2.60.1" apply false
}

// Keep the stable CI baseline on compileSdk 36 until API 37 is generally
// available to hosted runners. Newer AndroidX lines already require API 37,
// so pin the last stable API-36-compatible families across every module.
subprojects {
    configurations.configureEach {
        resolutionStrategy {
            force("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
            force("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
            force("androidx.hilt:hilt-navigation-compose:1.3.0")
            force("androidx.hilt:hilt-lifecycle-viewmodel-compose:1.3.0")
        }
    }
}
