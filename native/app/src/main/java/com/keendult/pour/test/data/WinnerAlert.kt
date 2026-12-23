package com.keendult.pour.test.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.keendult.pour.test.MainActivity
import com.keendult.pour.test.PourApp
import com.keendult.pour.test.R
import java.util.concurrent.TimeUnit

/**
 * 챌린지 1위 알림 (시안 mock/winner-alert). 알림 서버 없이, 챌린지에 올린 폰이 끝난 월요일 아침 9시(한국)쯤 순위를 한 번 읽어 1위일 때만 알림.
 * 서버에는 지난주 순위를 달라고만 하고 내 정보는 보내지 않음
 */
object WinnerAlert {
    const val CHANNEL = "challenge"; const val ID = 1; const val TAG = "winner"; const val WON = "won"
    private const val HOUR = 3_600_000L
    private fun prefs(c: Context) = c.getSharedPreferences("alert", 0)
    fun wanted(c: Context) = prefs(c).getBoolean("on", false)
    fun want(c: Context, on: Boolean) { prefs(c).edit { putBoolean("on", on) }; if (on) channel(c) else WorkManager.getInstance(c).cancelAllWorkByTag(TAG) }

    private fun channel(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "챌린지 결과", NotificationManager.IMPORTANCE_HIGH).apply { description = "지난주 챌린지에서 1위를 하면 알려요" })
    /** 폰 설정에서 막혀 있지 않은지 */
    fun allowed(c: Context): Boolean { val m = c.getSystemService(NotificationManager::class.java); return m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE }

    /** 이번 주 순위에 내 기록이 있으면 끝난 뒤 확인을 걸어 둠. 주마다 한 번이라 여러 번 불러도 하나 */
    fun plan(c: Context, week: String, to: Long, now: Long = System.currentTimeMillis()) {
        if (!wanted(c) || week.isEmpty() || to <= now) return
        WorkManager.getInstance(c).enqueueUniqueWork("$TAG-$week", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<Check>().addTag(TAG)
            .setInitialDelay(to + 9 * HOUR - now, TimeUnit.MILLISECONDS).setInputData(workDataOf("week" to week, "to" to to))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.MINUTES).build())
    }

    class Check(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
        override suspend fun doWork(): Result = if (check(applicationContext as PourApp, inputData.getString("week").orEmpty(), inputData.getLong("to", 0))) Result.success() else Result.retry()
    }

    /** 확인을 마쳤으면 true, 인터넷이 안 돼 나중에 다시 볼 것이면 false. 이틀이 지나면 그만둠 */
    suspend fun check(app: PourApp, week: String, to: Long, now: Long = System.currentTimeMillis()): Boolean {
        if (!wanted(app) || !allowed(app) || now > to + 48 * HOUR) return true
        val me = app.backup.book { Me.from(it) }
        if (!me.fixed || me.seen == week) return true   // 앱에서 축하 창을 먼저 봄
        val w = try { Week(app.net.call("/week?w=$week", null, BETA)) } catch (_: NetError) { app.trail.add("1위 알림 확인 실패"); return false }
        val top = w.ranks.firstOrNull() ?: return true
        app.trail.add("1위 알림 확인")
        if (top.who == me.who) show(app, w.recipe ?: top.name, top.score ?: 0, w.ranks.size)
        return true
    }

    private fun show(c: Context, recipe: String, score: Int, of: Int) {
        channel(c)
        val open = PendingIntent.getActivity(c, ID, Intent(c, MainActivity::class.java).putExtra(WON, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val t = "$recipe, ${score}점. " + if (of > 1) "${of}명 가운데 가장 높아요." else "이 레시피를 내린 유일한 사람이에요."
        c.getSystemService(NotificationManager::class.java).notify(ID, Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_trophy).setColor(0xFFFF8A1F.toInt())
            .setContentTitle("지난주 챌린지 1위예요").setContentText(t).setStyle(Notification.BigTextStyle().bigText(t)).setContentIntent(open).setAutoCancel(true).build())
    }
    fun clear(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(ID)
}
