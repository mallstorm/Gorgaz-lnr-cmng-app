plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

val releaseKeystorePath = providers.environmentVariable("GASLK_KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("GASLK_STORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("GASLK_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("GASLK_KEY_PASSWORD").orNull
val releaseSigningReady = listOf(
    releaseKeystorePath,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { !it.isNullOrBlank() } && releaseKeystorePath?.let { file(it).isFile } == true

// The chosen launcher artwork is stored as text so it can be versioned safely.
val generatedLauncherRes = layout.buildDirectory.dir("generated/res/launcherIcon")
val decodeLauncherFlame = tasks.register("decodeLauncherFlame") {
    val source = layout.projectDirectory.file("src/main/res/raw/launcher_flame_v7_b64.txt")
    val output = generatedLauncherRes.map { it.file("drawable-nodpi/ic_launcher_flame_v7.webp") }
    inputs.file(source)
    outputs.file(output)
    doLast {
        val encoded = source.asFile.readText().trim()
        val destination = output.get().asFile
        destination.parentFile.mkdirs()
        destination.writeBytes(java.util.Base64.getDecoder().decode(encoded))
    }
}

android {
    namespace = "app.gaslk"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.gaslk"
        minSdk = 28
        targetSdk = 36
        versionCode = 14041
        versionName = "0.14.27-beta41"
    }

    buildFeatures { compose = true; buildConfig = true }

    sourceSets.getByName("main").res.srcDir(generatedLauncherRes)

    val releaseSigningConfig = if (releaseSigningReady) {
        signingConfigs.create("release") {
            storeFile = file(releaseKeystorePath!!)
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    } else {
        null
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = releaseSigningConfig
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

tasks.named("preBuild") {
    dependsOn(decodeLauncherFlame)
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:security"))
    implementation(project(":core:network"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:database"))
    implementation(project(":core:data"))
    implementation(project(":core:reminders"))
    implementation(project(":core:session"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:home"))
    implementation(project(":feature:readings"))
    implementation(project(":feature:receipts"))
    implementation(project(":feature:payments"))
    implementation(project(":feature:accounts"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:profile"))
    implementation(project(":feature:service"))

    val bom = platform("androidx.compose:compose-bom:2026.06.00")
    implementation(bom)
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.browser:browser:1.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.navigation:navigation-compose:2.9.8")
    implementation("androidx.hilt:hilt-navigation-compose:1.4.0")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("com.google.dagger:hilt-android:2.60.1")
    ksp("com.google.dagger:hilt-compiler:2.60.1")

    implementation("com.squareup.okhttp3:okhttp:5.4.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
}
