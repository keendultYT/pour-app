import java.util.Properties

// 서명 키는 폰 앱과 같은 것 (같아야 나중에 두 앱이 서로 믿음)
val keyProps = Properties().apply {
    val f = file(System.getenv("POUR_TEST_KEYSTORE_PROPS") ?: rootProject.file("keystore.properties").path)
    if (f.exists()) f.inputStream().use { load(it) }
}
val play = providers.gradleProperty("play").isPresent

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "com.keendult.pour.wear"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        // 이름표가 폰 앱과 같아야 짝으로 봄. 예전 'Pour 워치'(com.keendult.pourwatch)와는 따로 깔림
        applicationId = if (play) "com.keendult.pour" else "com.keendult.pour.test"
        manifestPlaceholders["appName"] = if (play) "더블블룸" else "더블블룸 베타"
        minSdk = 30
        targetSdk = 36
        versionCode = 1005
        versionName = "2.1.2"
    }
    buildFeatures { compose = true; buildConfig = true }
    signingConfigs {
        if (keyProps.getProperty("storeFile") != null) create("release") {
            storeFile = file(keyProps.getProperty("storeFile"))
            storePassword = keyProps.getProperty("storePassword")
            keyAlias = keyProps.getProperty("keyAlias")
            keyPassword = keyProps.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "2g" } } }
}

dependencies {
    implementation(project(":core"))
    val bom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(bom); testImplementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.wear.compose:compose-foundation:1.7.2")
    implementation("androidx.wear:wear-ongoing:1.1.1")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.core:core-ktx:1.20.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(bom)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.82.0")
}
