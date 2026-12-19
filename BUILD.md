# 빌드

pour-watch와 같아요: JDK 17+, Gradle 8.14.3(`./gradlew`), AGP 8.13.2, Kotlin 2.1.21, compileSdk/targetSdk 34, minSdk 29.
라이브러리: androidx.webkit(웹 화면 ↔ 앱 메시지), androidx.core(FileProvider).

SDK는 `dl.google.com`에서 받아요(환경 허용 목록에 있어야 함). 설치 방법은 pour-watch/BUILD.md와 같아요.

```bash
echo "sdk.dir=/opt/android-sdk" > local.properties
./gradlew :app:assembleBetaDebug                     # 시험 앱
POUR_APP_KEYSTORE_PROPS=<키 설정 파일> ./gradlew :app:assembleProdRelease   # 배포용
```

맛(flavor) 두 가지, 폰에 같이 깔림:
- `beta`: 패키지 `com.keendult.pour.beta` · 'Pour β' · beta.keendult.com · 디버그 서명 → `app/build/outputs/apk/beta/debug/app-beta-debug.apk` → `python3 tools/apprel.py --phone "…"`(pour-guide) → pourtesting/app
- `prod`: 패키지 `com.keendult.pour` · 'Pour' · pour.keendult.com · **정식 키**(저장소 밖, keystore.properties 형식) → `app/build/outputs/apk/prod/release/app-prod-release.apk` → `python3 tools/apprel.py --prod "…"` → pour/app
- 주소·업데이트 주소는 `BuildConfig.START_URL`/`VERSION_URL`(build.gradle.kts 맛마다)
- 새 버전: build.gradle.kts의 그 맛 `versionCode` +1, `versionName`. 정식 키를 잃으면 배포용은 업데이트 불가
- 디버그 서명 키는 빌드한 기계마다 달라서 다른 기계에서 빌드한 APK로 덮으면 설치 실패 → 앱을 지우고 다시 설치(데이터도 지워지니 먼저 백업)
- 폰 크롬에서 `chrome://inspect`로 앱 안 웹 화면 디버깅 가능(USB 디버깅)
