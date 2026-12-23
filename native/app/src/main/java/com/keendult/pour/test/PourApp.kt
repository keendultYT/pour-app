package com.keendult.pour.test

import android.app.Application
import com.keendult.pour.test.data.Backup
import com.keendult.pour.test.data.Records
import com.keendult.pour.test.data.Shelf
import com.keendult.pour.test.scale.ScaleLink

class PourApp : Application(), androidx.work.Configuration.Provider {
    /** 1위 알림(data/WinnerAlert)의 예약이 처음 쓰일 때 준비됨 */
    override val workManagerConfiguration get() = androidx.work.Configuration.Builder().build()

    /** 앱 사용 로그. 폰에만 두고 의견을 보낼 때만 같이 감 */
    val trail by lazy { com.keendult.pour.test.data.Trail(filesDir) }
    override fun onCreate() { super.onCreate(); com.keendult.pour.test.data.Trail.watch(trail) }

    /** 글꼴은 앱 전체의 설정에서도 굵기를 읽으므로 여기서도 폰의 글씨 굵게를 뺌 */
    override fun attachBaseContext(base: android.content.Context) = super.attachBaseContext(base.createConfigurationContext(Looks.plain()))

    /** 소분 저울이 열려 있음 */
    var portioning = false
    /** 레시피북에서 내리는 중 */
    var brewing = false
    /** 레시피북에서 물을 붓는 중 */
    var pouring = false
    val scale by lazy { ScaleLink(this).also { s -> s.log = { trail.add("저울 · $it") }; s.other = ScaleLink(this, cup = true).also { it.other = s; it.log = { m -> trail.add("컵 저울 · $m") } } } }
    /** 서버 밑 컵 저울 (듀얼) */
    val cup get() = scale.other!!
    val mug by lazy { com.keendult.pour.test.scale.CupReader(cup) }
    /** 커뮤니티 서버. 시험에서는 가짜로 바꿈 */
    var net: com.keendult.pour.test.data.Net = com.keendult.pour.test.data.HttpNet { trail.add("서버 · $it") }
    /** 라벨 프린터 블루투스. 시험에서는 가짜로 바꿈 */
    var radio: com.keendult.pour.test.label.Radio = com.keendult.pour.test.label.BleRadio(this)
    val flavors by lazy { com.keendult.pour.test.data.Flavors(this) }
    val shelf by lazy { Shelf(this) }
    val records by lazy { Records(this) }
    val backup by lazy { Backup(this, records, shelf) }
}
