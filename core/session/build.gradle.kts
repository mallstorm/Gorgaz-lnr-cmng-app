plugins { id("com.android.library") }
android {
    namespace = "app.gaslk.core.session"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(project(":core:network"))
    implementation(project(":core:security"))
    implementation(project(":core:database"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
}
