package com.keendult.pour.test.roasting

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import com.keendult.pour.test.PourApp
import com.keendult.pour.test.R
import com.keendult.pour.test.scale.Link
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject

/** 실제 로스터로 볶는 자리. 앱 전체에 하나라서 화면을 닫거나 돌려도 볶기는 이어짐 */
class RoastDesk(private val app: PourApp, private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) {
    var wire: Wire? = null; private set
    var pilot: RoastPilot? = null; private set
    var last: Reading? = null; private set
    private var lastAt = 0.0; private var beat: Job? = null
    /** 화면이 보이고 있음: 그때는 소리 나는 알림을 띄우지 않음 */
    var watching = false
    val roasting get() = pilot?.busy == true
    private val live get() = wire.let { it != null && it.link == Link.ON && last != null && it.clock - lastAt < 4 }

    fun connect(demo: Boolean) {
        if (roasting || wire?.link == Link.CONNECTING) return
        use(if (demo) FakeRoaster(scope) else RoasterLink(app, scope, { app.trail.add(it) }) { roasting }); wire!!.connect()
    }
    fun use(w: Wire) { wire?.close(); wire = w; last = null; w.got = ::heard }
    fun close() { if (roasting) return; wire?.close(); wire = null; last = null }

    /** null = 시작함. 아니면 왜 안 되는지 */
    fun start(plan: String): String? {
        val w = wire; val r = last
        if (roasting) return "이미 볶는 중이에요"
        if (w == null || !live || r == null) return "로스터 신호가 없어요. 다시 연결해 주세요"
        if (r.bt > 60 || r.et > 120) return "로스터가 아직 뜨거워요. 원두 온도가 60℃ 아래로 식은 뒤에 시작해 주세요"
        val p = try { RoastPlan.from(JSONObject(plan)) } catch (_: JSONException) { null } catch (_: IllegalArgumentException) { null } ?: return "계획을 읽지 못했어요. 계획을 다시 골라 주세요"
        w.ready(p); pilot = RoastPilot(p, w::heat, w::fan).also { it.begin(w.clock, r) }; if (!w.demo) app.trail.add("실제 로스팅 시작")
        beat?.cancel(); beat = scope.launch { while (roasting) { pilot?.beat(w.clock); tell(); delay(if (w.demo) 125 else 500) }; if (!w.demo) delay(2500); ended() }   // 마지막 화력 끄기가 나갈 틈
        return null
    }
    private fun heard(r: Reading) { val w = wire ?: return; last = r; lastAt = w.clock; val p = pilot ?: return; if (p.busy) { p.read(w.clock, r); tell() } }
    private fun ended() { if (wire?.demo == false) app.trail.add("실제 로스팅 끝 · ${pilot?.why}"); RoastService.on?.finish(); note = null }
    /** 기록에 옮겨 적었음 */
    fun clear() { if (!roasting) pilot = null }
    /** 최근 앱에서 밀어 닫음: 화력부터 끔 */
    fun abandon() { pilot?.abandon() }

    fun state(from: Int): String = JSONObject().put("link", wire?.link?.name ?: "OFF").put("label", wire?.label ?: "").put("demo", wire?.demo ?: false).put("fail", wire?.fail ?: "").put("live", live)
        .put("now", last?.let { JSONObject().put("bt", it.bt).put("et", it.et).put("heat", it.heat).put("fan", it.fan) } ?: JSONObject.NULL).put("run", pilot?.json(from) ?: JSONObject.NULL).toString()

    // ---------- 알림 ----------
    var note: Pair<String, String>? = null; private set
    private var said: Any? = null
    private fun tell() {
        val p = pilot ?: return; if (!p.busy || wire?.demo != false) return
        val r = p.rows.lastOrNull(); val c = p.crack; val time = "%d:%02d".format(p.t / 60, p.t % 60)
        val urgent = when {
            p.lost -> "신호가 끊겼어요" to "로스터를 직접 보세요. 다이얼로 화력을 꺼 주세요"
            p.phase == RoastPilot.Phase.DROP -> "지금 기기 배출 버튼을 누르세요" to "화력은 껐고 팬은 100이에요"
            p.phase == RoastPilot.Phase.HOLD && p.why != RoastPilot.Why.DIAL && p.why != RoastPilot.Why.USER -> "자동을 멈췄어요" to "화력을 껐어요. 앱에서 확인해 주세요"
            c != null && p.phase == RoastPilot.Phase.ROAST && p.plan.rise - p.rise < 1.5 -> "곧 배출이에요" to "로스터 앞에서 기다려 주세요"
            else -> null
        }
        note = urgent ?: ("$time · ${"%.0f".format(r?.bt ?: 0.0)}℃" to p.plan.name)
        if (RoastService.on == null) { if (watching) try { app.startForegroundService(Intent(app, RoastService::class.java)) } catch (_: IllegalStateException) {} catch (_: SecurityException) {} } else RoastService.on?.show()
        if (urgent != null && said != urgent) { if (!watching) RoastService.call(app, urgent) }
        if (watching || urgent == null) RoastService.hush(app); said = urgent
    }
}

/** 실제로 볶는 동안 앱이 멈추지 않게 붙들어 둠 */
class RoastService : Service() {
    private var awake: PowerManager.WakeLock? = null; private var shown: Pair<String, String>? = null
    private val desk get() = (application as PourApp).roast
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        channels(this)
        try { ServiceCompat.startForeground(this, ID, note(this, desk.note ?: ("로스팅" to ""), LIVE), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) } catch (_: Exception) { stopSelf(); return START_NOT_STICKY }
        on = this
        if (!desk.roasting) finish()
        else if (awake == null) awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pour:roast").apply { setReferenceCounted(false); acquire(25 * 60_000L) }
        return START_NOT_STICKY
    }
    fun show() { val n = desk.note ?: return; if (n == shown) return; shown = n; getSystemService(NotificationManager::class.java).notify(ID, note(this, n, LIVE)) }
    fun finish() { on = null; ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onTaskRemoved(i: Intent?) { desk.abandon() }   // 화력을 끄라고 보낸 뒤 끝남 (RoastDesk.ended)
    override fun onDestroy() { if (on === this) on = null; awake?.let { if (it.isHeld) it.release() }; awake = null }

    companion object {
        const val ID = 3; private const val CALL_ID = 4; private const val LIVE = "roast"; private const val CALL = "roast-call"
        var on: RoastService? = null; private set
        private fun channels(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
            NotificationChannel(LIVE, "볶는 중", NotificationManager.IMPORTANCE_LOW).apply { description = "실제 로스터로 볶는 동안 시간과 온도를 보여 줘요" },
            NotificationChannel(CALL, "배출과 안전", NotificationManager.IMPORTANCE_HIGH).apply { description = "배출할 때와 신호가 끊겼을 때 알려요" }))
        fun open(c: Context, id: Int, bean: String? = null): PendingIntent = PendingIntent.getActivity(c, id, RoastingLabActivity.real(c, bean).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        private fun note(c: Context, n: Pair<String, String>, ch: String): Notification = Notification.Builder(c, ch).setSmallIcon(R.drawable.ic_pour).setColor(0xFFFF8A1F.toInt()).setContentTitle(n.first).setContentText(n.second)
            .setOngoing(ch == LIVE).setOnlyAlertOnce(ch == LIVE).setShowWhen(false).setCategory(if (ch == LIVE) Notification.CATEGORY_PROGRESS else Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open(c, ID))
            .apply { if (Build.VERSION.SDK_INT >= 31 && ch == LIVE) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }.build()
        fun call(c: Context, n: Pair<String, String>) { channels(c); c.getSystemService(NotificationManager::class.java).notify(CALL_ID, note(c, n, CALL)) }
        fun hush(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(CALL_ID)
    }
}
