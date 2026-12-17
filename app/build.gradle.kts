plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.keendult.pour"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.keendult.pour.beta"
        minSdk = 29
        targetSdk = 34
        versionCode = 12
        versionName = "0.12"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.core:core:1.13.1")
}
