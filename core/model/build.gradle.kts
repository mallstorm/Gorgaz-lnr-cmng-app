plugins {
    id("com.android.library")
}

android {
    namespace = "app.gaslk.core.model"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
