import java.util.Properties

// 배포용(prod) 정식 서명 키: 저장소 밖에 보관. 환경변수 POUR_APP_KEYSTORE_PROPS 또는 프로젝트 루트 keystore.properties (git에 안 올라감)
val keyProps = Properties().apply {
    val f = file(System.getenv("POUR_APP_KEYSTORE_PROPS") ?: rootProject.file("keystore.properties").path)
    if (f.exists()) f.inputStream().use { load(it) }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.keendult.pour"
    compileSdk = 34

    defaultConfig {
        minSdk = 29
        targetSdk = 34
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        if (keyProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keyProps.getProperty("storeFile"))
                storePassword = keyProps.getProperty("storePassword")
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
            }
        }
    }
    // beta: 시험 앱(베타 사이트, 디버그 키) · prod: 배포용(진짜 사이트, 정식 키). 폰에 둘 다 같이 깔림
    flavorDimensions += "site"
    productFlavors {
        create("beta") {
            dimension = "site"
            applicationId = "com.keendult.pour.beta"
            versionCode = 13
            versionName = "0.13"
            resValue("string", "app_name", "Pour β")
            buildConfigField("String", "START_URL", "\"https://beta.keendult.com/\"")
            buildConfigField("String", "VERSION_URL", "\"https://beta.keendult.com/app/version.json\"")
        }
        create("prod") {
            dimension = "site"
            applicationId = "com.keendult.pour"
            versionCode = 1
            versionName = "1.0"
            resValue("string", "app_name", "Pour")
            buildConfigField("String", "START_URL", "\"https://pour.keendult.com/\"")
            buildConfigField("String", "VERSION_URL", "\"https://pour.keendult.com/app/version.json\"")
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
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
    implementation("com.google.android.gms:play-services-auth:21.2.0")
}
