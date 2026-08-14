plugins { id("com.android.library") }
android {
    namespace = "app.gaslk.core.data"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
}
dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
}
