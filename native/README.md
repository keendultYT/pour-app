# POUR베타테스트 (코틀린 앱)

웹을 불러오지 않는 안드로이드 전용 앱. 지금 쓰는 앱(`app/`, 웹 화면)과 따로 설치됨: `com.keendult.pour.test`

- 0.3: 물건을 올리거나 내린 뒤 1초쯤 뒤에 가짜 유량이 솟던 것 고침 (무게가 확 뛰면 그 앞은 버림)
- 0.2: 유량을 신호마다 기울기로 계산 (늦음 1.2초 → 0.8초, 숫자 깜빡임 줄임. 웹 식과 다름: `Flow`)
- 0.1: 저울 화면, 기록, 홈 위젯, 체험 저울. 레시피·원두·커핑·입자 분석은 아직 없음
- 화면 배치는 창 크기로만 정함 (`ui/ScaleScreen.kt`). 세로 고정 없음, 반 접은 폴드는 접힌 줄에서 나눔
- 저울 규칙은 웹 `index.html`의 PARSE와 추출 끝 판정을 옮긴 것: `scale/Protocol.kt`, `scale/Meter.kt`. 웹에서 바뀌면 같이 고침
- 기록 저장 모양은 웹 `DB.history`와 같은 이름을 씀 (나중에 옮기기용)

## 빌드

`local.properties`에 `sdk.dir`, SDK platform 37.2와 build-tools 36.0.0 필요.

    ./gradlew :app:recordRoborazziDebug     # 규칙 시험 + 화면 사진 (app/build/shots)
    ./gradlew :app:assembleRelease          # 설치 파일

서명 키는 저장소에 넣지 않음. `POUR_TEST_KEYSTORE_PROPS`(또는 `native/keystore.properties`)로 위치를 알려 줌: storeFile, storePassword, keyAlias, keyPassword.
같은 키로 서명해야 지우지 않고 덮어 설치됨.
서명 인증서 SHA-256: ff7939300ad2c27796cefbb6bc6ca2dea6d44406ed10c4588ca7949b5bf3bcc9

클라우드에서 `gcp.mirrors.maven.org`가 막히면 `~/.gradle/init.d`에서 Maven Central 주소를
`https://maven-central.storage-download.googleapis.com/maven2/`로 바꿈.
