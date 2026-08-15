plugins { id("com.android.library") }
android {
    namespace = "app.gaslk.core.reminders"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
}
dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    testImplementation("junit:junit:4.13.2")
}
