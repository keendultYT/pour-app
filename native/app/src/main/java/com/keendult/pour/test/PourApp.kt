package com.keendult.pour.test

import android.app.Application
import com.keendult.pour.test.data.Backup
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.data.Shelf
import com.keendult.pour.test.scale.ScaleLink

open class PourApp : Application(), androidx.work.Configuration.Provider {
    /** 1위 알림(data/WinnerAlert)의 예약이 처음 쓰일 때 준비됨 */
    override val workManagerConfiguration get() = androidx.work.Configuration.Builder().build()

    /** 앱 사용 로그. 폰에만 두고 의견을 보낼 때만 같이 감 */
    val trail by lazy { com.keendult.pour.test.data.Trail(filesDir) }
    /** 앱을 열 때 로고가 잠깐 나오는지 (화면 시험에서만 끔) */
    open val opens get() = true
    override fun onCreate() { super.onCreate(); com.keendult.pour.test.data.Trail.watch(trail); Sounds.load(this, greets); com.keendult.pour.test.data.Mills.more(try { assets.open("start-sites.json").use { it.readBytes().decodeToString() } } catch (_: java.io.IOException) { null }) }

    /** 글꼴은 앱 전체의 설정에서도 굵기를 읽으므로 여기서도 폰의 글씨 굵게를 뺌 */
    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(base.createConfigurationContext(Looks.plain()))

    /** 내리던 것 적어 두기 · 내리는 동안의 알림 */
    val running by lazy { com.keendult.pour.test.data.Running(filesDir) }
    val guard by lazy { Guard(this) }
    /** 영수증 글자 읽기 */
    open val eyes: com.keendult.pour.test.data.Eyes by lazy { com.keendult.pour.test.data.PlayEyes(this) }
    /** 처음 연 사람에게 첫 안내를 보여 줌. 화면 시험에서는 끔 */
    open val greets get() = true

    /** 레벨업과 '처음 해봤어요' 알림을 띄움. 다른 화면 시험에서는 끔 */
    open val cheers get() = true
    /** 첫 완주자를 찾는 중인지: 우리 사이트의 작은 파일 하나를 읽음. 보내는 것은 없음 */
    open suspend fun finisherOpen(): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val c = java.net.URL(if (com.keendult.pour.test.data.BETA) "https://beta.keendult.com/app.json" else "https://pour.keendult.com/app.json").openConnection() as java.net.HttpURLConnection
            try { c.connectTimeout = 6000; c.readTimeout = 6000; c.useCaches = false; org.json.JSONObject(c.inputStream.use { it.readBytes().decodeToString() }).optBoolean("finisher") } finally { c.disconnect() }
        } catch (_: java.io.IOException) { false } catch (_: org.json.JSONException) { false }
    }

    /** 내리다 만 것을 이어 갈지 묻는 중: 그동안 저울 화면이 새 추출을 시작하지 않게 */
    var holding = false
    /** 소분 저울이 열려 있음 */
    var portioning = false
    /** 레시피북에서 내리는 중 */
    var brewing = false
    /** 레시피북에서 물을 붓는 중 */
    var pouring = false
    val scale by lazy { ScaleLink(this).also { s -> s.log = { trail.add("저울 · $it") }; s.other = ScaleLink(this, cup = true).also { it.other = s; it.log = { m -> trail.add("컵 저울 · $m") } } } }
    /** 레버 머신의 압력센서 */
    val gauge by lazy { com.keendult.pour.test.scale.PressureLink(this).also { it.log = { m -> trail.add("압력센서 · $m") }; scale.gauge = it } }
    /** 서버 밑 컵 저울 (듀얼) */
    val cup get() = scale.other!!
    val mug by lazy { com.keendult.pour.test.scale.CupReader(cup) }
    /** 커뮤니티 서버. 시험에서는 가짜로 바꿈 */
    var net: com.keendult.pour.test.data.Net = com.keendult.pour.test.data.HttpNet { trail.add("서버 · $it") }
    /** 라벨 프린터 블루투스. 시험에서는 가짜로 바꿈 */
    var radio: com.keendult.pour.test.label.Radio = com.keendult.pour.test.label.BleRadio(this)
    /** 레시피북에 보이는 레시피 (AI 연결이 읽음) */
    @Volatile var recipes: List<com.keendult.pour.test.data.Recipe> = emptyList()
    /** 지금 와이파이에서 이 폰의 주소. 시험에서는 가짜로 바꿈 */
    var house: com.keendult.pour.test.ailink.House = com.keendult.pour.test.ailink.WifiHouse(this)
    /** 와이파이에서 이 폰의 주소. 와이파이가 아니면 없음 */
    @Volatile var home: java.net.InetAddress? = null
    /** AI 연결. 열쇠가 들어 있어 폰 백업에 안 담기는 자리에 둠 */
    val link by lazy { com.keendult.pour.test.ailink.AiLink(java.io.File(noBackupFilesDir, "ailink.json"), com.keendult.pour.test.ailink.Desk({ shelf.beans.value }, { records.list.value }, { recipes })) }
    /** 추출 조언을 물어볼 사용자의 AI. 키가 들어 있어 폰 백업에 안 담기는 자리에 잠가 둠 */
    val myAi by lazy { com.keendult.pour.test.ailink.MyAiFile(java.io.File(noBackupFilesDir, "myai.json"), locker) }
    /** 시험에서는 가짜로 바꿈 */
    open val locker: com.keendult.pour.test.ailink.Locker get() = com.keendult.pour.test.ailink.PhoneLocker()
    val caller by lazy { com.keendult.pour.test.ailink.AiCaller { trail.add("추출 조언 · $it") } }
    /** Ollama · LM Studio의 기본 포트 */
    open fun pcPort(lm: Boolean) = if (lm) 1234 else 11434
    open fun aiBase(k: com.keendult.pour.test.ailink.AiKind) = k.base
    /** 워치 블루투스. 시험에서는 가짜로 바꿈 */
    open val air: com.keendult.pour.test.watch.Air by lazy { com.keendult.pour.test.watch.BleAir(this) }
    val watch by lazy {
        com.keendult.pour.test.watch.WatchLink(air, getSharedPreferences("watch", 0), kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate),
            { recipes.takeIf { it.isNotEmpty() } }, { l -> records.merge(l, false).also { if (it > 0) com.keendult.pour.test.widget.updateWidgets(this) } }, { inBrew },
        ).also { w -> w.say = { scale.say(it) }; w.log = { trail.add("워치 · $it") } }
    }
    /** 물을 붓는 중 (저울 화면이든 레시피북이든) */
    val inBrew get() = pouring || flowing
    /** 저울 화면에서 재는 중 */
    var flowing = false
    val flavors by lazy { com.keendult.pour.test.data.Flavors(this) }
    val shelf by lazy { Shelf(this) }
    /** 실제 로스터 */
    val roast by lazy { com.keendult.pour.test.roasting.RoastDesk(this) }
    val records by lazy { Records(this) }
    val backup by lazy { Backup(this, records, shelf, green) }
    /** 생두와 실제 로스팅 */
    val green by lazy { com.keendult.pour.test.data.Green(this) }
}
