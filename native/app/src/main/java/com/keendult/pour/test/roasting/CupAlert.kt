package com.keendult.pour.test.roasting

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.keendult.pour.test.R
import java.util.concurrent.TimeUnit

/** 커핑할 날 아침에 한 번 알림. 볶은 기록마다 하나이고, 날을 바꾸면 갈아 끼움 */
object CupAlert {
    private const val CHANNEL = "cupping"; private const val TAG = "cup"
    fun allowed(c: Context) = c.getSystemService(NotificationManager::class.java).let { m -> m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE }
    fun plan(c: Context, roast: String, bean: String, name: String, at: Long, now: Long = System.currentTimeMillis()) {
        if (roast.isEmpty()) return; if (at <= now) { cancel(c, roast); return }
        WorkManager.getInstance(c).enqueueUniqueWork("$TAG-$roast", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<Ring>().addTag(TAG).setInitialDelay(at - now, TimeUnit.MILLISECONDS).setInputData(workDataOf("bean" to bean, "name" to name.take(60))).build())
    }
    fun cancel(c: Context, roast: String) { WorkManager.getInstance(c).cancelUniqueWork("$TAG-$roast") }
    class Ring(c: Context, p: WorkerParameters) : Worker(c, p) {
        override fun doWork(): Result { show(applicationContext, inputData.getString("bean").orEmpty(), inputData.getString("name").orEmpty()); return Result.success() }
    }
    fun show(c: Context, bean: String, name: String) {
        val m = c.getSystemService(NotificationManager::class.java); m.createNotificationChannel(NotificationChannel(CHANNEL, "커핑할 날", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "볶을 때 정한 커핑 날에 알려요" }); val id = 100 + (bean.hashCode() and 0xffff)
        m.notify(id, Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_pour).setColor(0xFFFF8A1F.toInt()).setContentTitle("오늘은 커핑하는 날이에요").setContentText("$name, 맛을 남기면 다음 계획에 써요").setAutoCancel(true).setContentIntent(RoastService.open(c, id, bean)).build())
    }
}
