# Pour 앱 (시험판)

https://beta.keendult.com 을 띄우는 안드로이드 앱. 웹 화면은 그대로 쓰고 **블루투스만 앱이 직접** 처리해요.

- 웹의 `navigator.bluetooth`를 앱이 대신 만들어요 (`app/src/main/assets/bridge.js` → `Ble.kt`). 웹 코드는 바꾸지 않아요.
- 한 번 고른 저울·워치는 앱이 기억해요(`getDevices`). 다음부터는 앱을 열면 신호가 잡히는 대로 고르기 창 없이 바로 붙어요. 크롬 실험 기능은 필요 없어요.
- 화면 켜 두기(`navigator.wakeLock`), 파일 받기(`<a download>` → 다운로드/Pour), 공유(`navigator.share` → 안드로이드 공유 창), 사진 찍기, 위치도 앱이 처리해요.
- 데이터(localStorage·IndexedDB)는 크롬과 따로예요. 백업 파일로 옮겨요.
- 구글 드라이브 자동 백업은 앱 안에서는 안 돼요(구글이 앱 안 로그인 창을 막음).

빌드는 [BUILD.md](BUILD.md).

- `native/`는 셋으로 나뉘어요: `core`(저울·추출·기록, 폰과 워치가 함께 씀) · `app`(폰) · `wear`(워치).
