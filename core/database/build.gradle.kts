plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "app.gaslk.core.database"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
}

dependencies {
    // DashboardCacheStore exposes DashboardSnapshot in its public API.
    api(project(":core:model"))
    implementation(project(":core:security"))
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
}
