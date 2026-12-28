package com.keendult.pour.test.roasting

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.keendult.pour.test.PourApp
import com.keendult.pour.test.R
import com.keendult.pour.test.data.RoastDay
import com.keendult.pour.test.data.roastDay
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** 다음 볶을 날 아침 9시에 한 번. 켠 사람에게만. 울리기 전에 남은 원두로 다시 셈해서, 날이 밀렸으면 그날로 옮김 */
object RoastAlert {
    private const val CHANNEL = "roastday"; private const val NAME = "roast-day"; private const val ID = 7301
    private fun prefs(c: Context) = c.getSharedPreferences("roastday", Context.MODE_PRIVATE)
    fun wanted(c: Context) = prefs(c).getBoolean("on", false)
    fun want(c: Context, on: Boolean) { prefs(c).edit { putBoolean("on", on); remove("rang") }; if (on) channel(c) else WorkManager.getInstance(c).cancelUniqueWork(NAME) }
    fun allowed(c: Context) = c.getSystemService(NotificationManager::class.java).let { m -> m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE }
    private fun channel(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "다음 볶을 날", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "남은 원두가 떨어지기 전에 볶을 날을 알려요" })

    private fun nine(day: Long) = Calendar.getInstance().run { timeInMillis = day; set(Calendar.HOUR_OF_DAY, 9); timeInMillis }
    /** 울릴 때. 볶을 날이 이미 지났으면 다음 9시 */
    internal fun at(d: RoastDay, now: Long): Long { var t = nine(maxOf(d.by, d.today)); if (t <= now) t = nine(com.keendult.pour.test.data.shift(d.today, 1)); return t }
    /** [last] = 마지막으로 볶은 기록. 한 번 알렸으면 다시 볶을 때까지 조용히 */
    fun plan(c: Context, d: RoastDay?, last: String?, now: Long = System.currentTimeMillis()) {
        if (!wanted(c)) return; val w = WorkManager.getInstance(c)
        if (d == null || prefs(c).getString("rang", null) == last) { w.cancelUniqueWork(NAME); return }
        w.enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<Ring>().setInitialDelay(at(d, now) - now, TimeUnit.MILLISECONDS).build())
    }
    class Ring(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) { override suspend fun doWork(): Result { ring(applicationContext as PourApp); return Result.success() } }
    /** 알렸으면 true */
    internal suspend fun ring(app: PourApp, now: Long = System.currentTimeMillis()): Boolean {
        if (!wanted(app)) return false
        app.green.load(); app.shelf.load(); app.records.load(); val k = app.green.book.value; val last = k.lastReal()?.id
        val d = roastDay(k, app.shelf.beans.value, app.records.list.value, now) ?: return false; if (prefs(app).getString("rang", null) == last) return false
        if (d.by > d.today) {   // 일하는 중에 같은 이름을 갈아 끼우면 자기가 취소되므로 뒤에 붙임
            WorkManager.getInstance(app).enqueueUniqueWork(NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, OneTimeWorkRequestBuilder<Ring>().setInitialDelay(at(d, now) - now, TimeUnit.MILLISECONDS).build()); return false
        }
        channel(app); prefs(app).edit { putString("rang", last) }; val b = k.bean(d.green)
        app.getSystemService(NotificationManager::class.java).notify(ID, Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_pour).setColor(0xFFFF8A1F.toInt()).setContentTitle(if (d.by == d.today) "오늘 볶으면 이어서 마셔요" else "원두가 곧 떨어져요")
            .setContentText("남은 원두는 약 ${d.cups}잔, 디개싱은 ${d.rest}일이에요" + (b?.let { " · ${it.name}" } ?: "")).setAutoCancel(true).setContentIntent(RoastService.open(app, ID, b?.id)).build())
        return true
    }
}
