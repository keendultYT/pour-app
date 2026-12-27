# 꺼짐 기록(data/Trail.kt)에 클래스·함수 이름이 그대로 남도록. 줄 번호는 바뀌므로 같은 커밋을 다시 빌드한 mapping.txt로 r8 retrace
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
# QR 촬영(구글 코드 스캐너): 매니페스트에 이름으로만 적힌 등록 클래스를 이름으로 만들어 씀. 생성자가 빠지면 스캐너가 안 열림
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
# 로스팅 게임이 앱을 부르는 함수 (RoastingLabActivity.Host)
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
