plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "app.gaslk.core.network"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
}

dependencies {
    // Public network contracts expose core models and PersistentCookieJar extends OkHttp CookieJar.
    api(project(":core:model"))
    implementation(project(":core:security"))
    api("com.squareup.okhttp3:okhttp:5.4.0")
    implementation("org.jsoup:jsoup:1.23.1")
    // jsoup public nullability annotations are compile-only; expose them to Kotlin type enhancement.
    compileOnly("org.jspecify:jspecify:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    testImplementation("junit:junit:4.13.2")
}
