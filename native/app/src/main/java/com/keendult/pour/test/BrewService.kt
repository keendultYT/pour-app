package com.keendult.pour.test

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
import com.keendult.pour.test.data.clock

/** 알림에 보일 지금 추출 */
data class Now(val name: String, val seconds: Double, val weight: Double, val say: String, /** 다 내릴 때까지를 1로. 모르면 null */ val far: Double? = null)

/** 저울로 내리는 동안에만 알림을 띄워 둠: 다른 앱을 보거나 화면이 꺼져도 안드로이드가 재기를 멈추지 않음 */
class Guard(private val ctx: Context) {
    var now: Now? = null; private set
    private var asked = false
    private var shown = -9.0
    private var said = ""

    /** 내리는 중이면 [n], 아니면 null. 자주 불러도 알림은 1초에 한 번 */
    fun show(t: Double, n: Now?) {
        if (n == null) { stop(); return }
        now = n
        if (!asked) {
            asked = true; shown = t; said = n.say; channel(ctx)
            // 화면에 보이는 동안 시작하므로 보통 되지만, 안 되면 알림 없이 그대로 잼 (2초마다 적어 두는 것은 그대로)
            try { ctx.startForegroundService(Intent(ctx, BrewService::class.java)) } catch (_: Exception) {}
        } else if (t - shown >= 1 || n.say != said && t - shown >= .3) { shown = t; said = n.say; if (BrewService.on != null) ctx.getSystemService(NotificationManager::class.java).notify(BrewService.ID, BrewService.note(ctx, n)) }
    }
    fun stop() { now = null; if (asked) { asked = false; BrewService.on?.finish() } }

    companion object {
        const val CHANNEL = "brew"
        fun channel(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "내리는 중", NotificationManager.IMPORTANCE_LOW).apply { description = "내리는 동안 시간과 무게를 보여요"; setShowBadge(false) })
        fun allowed(c: Context): Boolean { val m = c.getSystemService(NotificationManager::class.java); return m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE }
    }
}

class BrewService : Service() {
    private var awake: PowerManager.WakeLock? = null
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val n = (application as PourApp).guard.now
        Guard.channel(this)
        // 시작하자마자 끝났어도 안드로이드는 이 호출을 꼭 바람
        try { ServiceCompat.startForeground(this, ID, note(this, n ?: Now("", 0.0, 0.0, "")), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) } catch (_: Exception) { stopSelf(); return START_NOT_STICKY }
        on = this
        if (n == null) finish()
        else if (awake == null) awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pour:brew").apply { setReferenceCounted(false); acquire(30 * 60_000L) }
        return START_NOT_STICKY
    }
    fun finish() { on = null; ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
    /** 최근 앱에서 밀어 닫음. 내리던 것은 적어 두었으니 다시 열면 이어 감 */
    override fun onTaskRemoved(i: Intent?) = finish()
    override fun onDestroy() { if (on === this) on = null; awake?.let { if (it.isHeld) it.release() }; awake = null }

    companion object {
        const val ID = 2
        var on: BrewService? = null; private set
        fun note(c: Context, n: Now): Notification = Notification.Builder(c, Guard.CHANNEL).setSmallIcon(R.drawable.ic_pour).setColor(0xFFFF8A1F.toInt()).setSubText(n.name.ifEmpty { null })
            .setContentTitle("${clock(n.seconds)} · ${Math.round(n.weight)}g").setContentText(n.say).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setCategory(Notification.CATEGORY_PROGRESS).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(PendingIntent.getActivity(c, ID, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .apply { n.far?.let { setProgress(1000, (it * 1000).toInt(), false) }; if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }.build()
    }
}
