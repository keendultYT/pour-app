import java.util.Properties

// 서명 키는 저장소 밖에: 환경변수 POUR_TEST_KEYSTORE_PROPS 또는 native/keystore.properties (git에 안 올라감)
val keyProps = Properties().apply {
    val f = file(System.getenv("POUR_TEST_KEYSTORE_PROPS") ?: rootProject.file("keystore.properties").path)
    if (f.exists()) f.inputStream().use { load(it) }
}

// 구글 플레이에 올릴 것: -Pplay (이름표 com.keendult.pour, 이름 더블블룸, 공식 커뮤니티). 없으면 지금처럼 POUR베타테스트
val play = providers.gradleProperty("play").isPresent

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "com.keendult.pour.test"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = if (play) "com.keendult.pour" else "com.keendult.pour.test"
        manifestPlaceholders["appName"] = if (play) "더블블룸" else "더블블룸 베타"
        buildConfigField("boolean", "BETA", (!play).toString())   // 커뮤니티·의견·주문 읽기가 가는 곳: 플레이 앱은 공식, 나머지는 베타
        minSdk = 29
        targetSdk = 36
        versionCode = 91
        versionName = "0.91"
    }
    // 시작 분쇄도의 다른 사이트 자료: 쓰라는 허락을 받기 전이라 저장소에는 없고, 폴더를 알려 줄 때만 시험 앱에 들어감. 플레이에 올리는 앱에는 넣지 않음
    if (!play) System.getenv("POUR_SITES")?.let { sourceSets.getByName("main").assets.srcDir(it) }
    // 로스팅 게임(assets/roasting): 게임 파일은 저장소에 없고, 폴더를 알려 줄 때 들어감. 없으면 연습 탭의 메뉴도 숨음
    System.getenv("POUR_ROAST")?.let { sourceSets.getByName("main").assets.srcDir(it) }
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
            // 안 쓰는 코드·그림 빼기(R8). 이름은 바꾸지 않아서 의견에 붙는 꺼짐 기록을 그대로 읽을 수 있음
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "2g"; it.maxParallelForks = 3; it.systemProperty("sun.net.http.allowRestrictedHeaders", "true") } } }
}

dependencies {
    implementation(project(":core"))   // 저울 연결 · 추출 안내 · 레시피 · 기록: 워치 앱과 같이 씀
    val bom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(bom); testImplementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-adaptive-navigation-suite")
    implementation("androidx.compose.material3.adaptive:adaptive:1.3.0")
    implementation("androidx.compose.material3.adaptive:adaptive-navigation3:1.3.0")
    implementation("androidx.navigation3:navigation3-ui:1.2.2")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.13.0")

    implementation("androidx.work:work-runtime:2.12.0")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-korean:16.0.2")   // 영수증 글자 읽기: 폰 안에서, 인식 자료는 플레이 서비스가 받아 둠
    implementation("com.google.zxing:core:3.5.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.window:window-testing:1.5.0")   // 접은 자세 흉내 (구글)
    debugImplementation(bom)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.82.0")
}
