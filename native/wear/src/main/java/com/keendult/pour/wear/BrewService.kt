package com.keendult.pour.wear

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status

/** 내리는 동안만: 화면이 꺼지거나 시계 화면으로 나가도 재기를 멈추지 않고, 시계 화면 아래 아이콘으로 돌아올 수 있음 */
class BrewService : Service() {
    private var awake: PowerManager.WakeLock? = null
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val say = (application as WearApp).now
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "내리는 중", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_pour).setContentTitle("내리는 중").setContentText(say.orEmpty()).setOngoing(true).setCategory(NotificationCompat.CATEGORY_WORKOUT).setContentIntent(open)
        OngoingActivity.Builder(applicationContext, ID, n).setStaticIcon(R.drawable.ic_pour).setTouchIntent(open).setStatus(Status.Builder().addTemplate(say ?: "내리는 중").build()).build().apply(applicationContext)
        // 시작하자마자 끝났어도 안드로이드는 이 호출을 꼭 바람
        try { ServiceCompat.startForeground(this, ID, n.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) } catch (_: Exception) { stopSelf(); return START_NOT_STICKY }
        if (say == null) stopSelf()
        else if (awake == null) awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bloom:brew").apply { setReferenceCounted(false); acquire(30 * 60_000L) }
        return START_NOT_STICKY
    }
    override fun onDestroy() { awake?.let { if (it.isHeld) it.release() }; awake = null }

    companion object {
        private const val ID = 2
        private const val CHANNEL = "brew"
        /** 화면에 보이는 동안 부름. 안 되면 알림 없이 그대로 잼 */
        fun start(c: Context, say: String) { (c.applicationContext as WearApp).now = say; try { c.startForegroundService(Intent(c, BrewService::class.java)) } catch (_: Exception) {} }
        fun stop(c: Context) { val a = c.applicationContext as WearApp; if (a.now == null) return; a.now = null; c.stopService(Intent(c, BrewService::class.java)) }
    }
}
