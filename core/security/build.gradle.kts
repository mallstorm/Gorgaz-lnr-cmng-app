plugins {
    id("com.android.library")
}

android {
    namespace = "app.gaslk.core.security"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
}


dependencies {
    implementation("androidx.biometric:biometric:1.1.0")
}
