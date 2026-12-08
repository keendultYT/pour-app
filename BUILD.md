# 빌드

pour-watch와 같아요: JDK 17+, Gradle 8.14.3(`./gradlew`), AGP 8.13.2, Kotlin 2.1.21, compileSdk/targetSdk 34, minSdk 29.
라이브러리: androidx.webkit(웹 화면 ↔ 앱 메시지), androidx.core(FileProvider).

SDK는 `dl.google.com`에서 받아요(환경 허용 목록에 있어야 함). 설치 방법은 pour-watch/BUILD.md와 같아요.

```bash
echo "sdk.dir=/opt/android-sdk" > local.properties
./gradlew :app:assembleDebug
```

결과: `app/build/outputs/apk/debug/app-debug.apk` (디버그 서명, 직접 설치 시험용)

- 패키지 `com.keendult.pour.beta`, 첫 주소는 `MainActivity.START_URL`
- 새 버전: `app/build.gradle.kts`의 `versionCode` +1, `versionName`
- 디버그 서명 키는 빌드한 기계마다 달라서 다른 기계에서 빌드한 APK로 덮으면 설치 실패 → 앱을 지우고 다시 설치(데이터도 지워지니 먼저 백업)
- 폰 크롬에서 `chrome://inspect`로 앱 안 웹 화면 디버깅 가능(USB 디버깅)
